package io.github.winplaybox.jsoncompat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Entry points. Every check runs in-process on local files, never touches the network, and never modifies
 * fixtures. Snapshots are only written when {@code JSONCOMPAT_UPDATE=true} or {@code -Djsoncompat.update=true}.
 */
public final class JsonCompat {
    /** Environment variable that enables snapshot updates. */
    public static final String UPDATE_ENV = "JSONCOMPAT_UPDATE";
    /** System property that enables snapshot updates. */
    public static final String UPDATE_PROPERTY = "jsoncompat.update";

    private JsonCompat() {}

    /** Asserts that every fixture in {@code json-compat/<contractId>/fixtures} decodes with the current decoder. */
    public static <T> void assertBackwardReadable(String contractId, Decoder<T> currentDecoder) {
        assertBackwardReadable(contractId, Fixtures.load(contractId), currentDecoder);
    }

    public static <T> void assertBackwardReadable(String contractId, Fixtures fixtures, Decoder<T> currentDecoder) {
        backward(contractId, fixtures, currentDecoder, null, null, CompatPolicy.defaults());
    }

    /**
     * Full backward-read check.
     *
     * @param encoder  optional; when given and {@link CompatPolicy#losslessRead()} is on, each decoded value is
     *                 re-encoded and fields that were silently dropped or changed are reported
     * @param verifier optional per-value assertions (e.g. defaults applied to old payloads)
     */
    public static <T> void assertBackwardReadable(String contractId, Fixtures fixtures, Decoder<T> currentDecoder,
            Encoder<T> encoder, Consumer<T> verifier, CompatPolicy policy) {
        backward(contractId, fixtures, currentDecoder, encoder, verifier, policy);
    }

    /** Asserts that encoding {@code value} matches {@code json-compat/<contractId>/snapshot.json} semantically. */
    public static <T> void assertStableEncoding(String contractId, T value, Encoder<T> encoder) {
        assertStableEncoding(contractId, value, encoder, CompatPolicy.defaults());
    }

    public static <T> void assertStableEncoding(String contractId, T value, Encoder<T> encoder, CompatPolicy policy) {
        Path snapshot = Fixtures.contractDir(contractId).resolve("snapshot.json");
        List<Diagnostic> out = new ArrayList<>();
        JsonValue actual = encodeAndParse(value, encoder, policy, "current-encoder", out);
        if (actual == null) {
            throw new JsonCompatFailure(contractId, "stable encoding", out);
        }
        boolean update = updateRequested();
        if (!Files.exists(snapshot)) {
            if (update) {
                write(snapshot, Json.canonical(actual));
                System.err.println("[jsoncompat] created snapshot " + snapshot);
                return;
            }
            out.add(new Diagnostic(Code.SNAPSHOT_MISSING, "snapshot", "$", null, null,
                    "no approved snapshot at " + snapshot + "; run with " + UPDATE_ENV + "=true to create it and commit the file"));
            throw new JsonCompatFailure(contractId, "stable encoding", out);
        }
        JsonValue expected = parse(read(snapshot), policy, "snapshot", out);
        if (expected == null) {
            throw new JsonCompatFailure(contractId, "stable encoding", out);
        }
        List<Diagnostic> diffs = JsonDiff.compare(expected, actual, policy, "snapshot");
        if (diffs.isEmpty()) {
            return;
        }
        if (update) {
            write(snapshot, Json.canonical(actual));
            StringBuilder sb = new StringBuilder("[jsoncompat] updated snapshot " + snapshot + "; review the diff before committing:");
            diffs.forEach(d -> sb.append("\n  ").append(d));
            System.err.println(sb);
            return;
        }
        throw new JsonCompatFailure(contractId, "stable encoding", diffs);
    }

    /**
     * Forward-read check: payloads written by the current encoder must still be readable by an older release
     * (for rolling deploys or consumers that upgrade later).
     */
    public static <T> void assertForwardReadable(String contractId, T value, Encoder<T> currentEncoder, Decoder<?> legacyDecoder) {
        List<Diagnostic> out = new ArrayList<>();
        String json;
        try {
            json = currentEncoder.encode(value);
        } catch (Exception e) {
            out.add(failure(Code.ENCODE_FAILED, "current-encoder", e));
            throw new JsonCompatFailure(contractId, "forward read", out);
        }
        try {
            legacyDecoder.decode(json);
        } catch (Exception e) {
            out.add(failure(Code.DECODE_FAILED, "legacy-decoder", e));
            throw new JsonCompatFailure(contractId, "forward read", out);
        }
    }

    private static <T> void backward(String contractId, Fixtures fixtures, Decoder<T> decoder, Encoder<T> encoder,
            Consumer<T> verifier, CompatPolicy policy) {
        List<Diagnostic> out = new ArrayList<>();
        int checked = 0;
        for (Fixture f : fixtures.list()) {
            if (policy.minimumFixtureVersion() != null
                    && Fixtures.compareVersions(f.version(), policy.minimumFixtureVersion()) < 0) {
                continue;
            }
            checked++;
            JsonValue tree = parse(f.json(), policy, f.version(), out);
            if (tree == null) {
                continue;
            }
            T value;
            try {
                value = decoder.decode(f.json());
            } catch (Exception e) {
                out.add(failure(Code.DECODE_FAILED, f.version(), e));
                continue;
            }
            if (verifier != null) {
                try {
                    verifier.accept(value);
                } catch (AssertionError | RuntimeException e) {
                    out.add(new Diagnostic(Code.VERIFICATION_FAILED, f.version(), "$", null, null,
                            e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "")));
                    continue;
                }
            }
            if (encoder != null && policy.losslessRead()) {
                JsonValue again = encodeAndParse(value, encoder, policy, f.version(), out);
                if (again != null) {
                    CompatPolicy readPolicy = CompatPolicy.builder()
                            .allowAddedFields(true)
                            .nullEqualsAbsent(policy.nullEqualsAbsent())
                            .strictNumberFormat(policy.strictNumberFormat())
                            .showValues(policy.showValues())
                            .discriminators(policy.discriminators().toArray(String[]::new))
                            .limits(policy.limits())
                            .build();
                    for (Diagnostic d : JsonDiff.compare(tree, again, readPolicy, f.version())) {
                        if (!ignored(policy, d.path())) {
                            out.add(d);
                        }
                    }
                }
            }
        }
        if (checked == 0) {
            out.add(new Diagnostic(Code.NO_FIXTURES, "fixtures", "$", null, null,
                    "no fixtures in the support window; add files under " + Fixtures.contractDir(contractId).resolve("fixtures")));
        }
        if (!out.isEmpty()) {
            throw new JsonCompatFailure(contractId, "backward read", out);
        }
    }

    private static boolean ignored(CompatPolicy policy, String path) {
        return policy.isIgnored(path);
    }

    private static <T> JsonValue encodeAndParse(T value, Encoder<T> encoder, CompatPolicy policy, String source, List<Diagnostic> out) {
        String json;
        try {
            json = encoder.encode(value);
        } catch (Exception e) {
            out.add(failure(Code.ENCODE_FAILED, source, e));
            return null;
        }
        return parse(json, policy, source, out);
    }

    private static JsonValue parse(String json, CompatPolicy policy, String source, List<Diagnostic> out) {
        try {
            return Json.parse(json, policy.limits());
        } catch (Json.ParseException e) {
            out.add(new Diagnostic(e.isLimit() ? Code.LIMIT_EXCEEDED : Code.MALFORMED_JSON, source, "$", null, null, e.getMessage()));
            return null;
        }
    }

    /** Exception messages can echo payload values, so only the exception type is reported. */
    private static Diagnostic failure(Code code, String source, Exception e) {
        return new Diagnostic(code, source, "$", null, null, e.getClass().getName());
    }

    static boolean updateRequested() {
        return "true".equalsIgnoreCase(System.getenv(UPDATE_ENV)) || Boolean.getBoolean(UPDATE_PROPERTY);
    }

    private static String read(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(Path p, String s) {
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, s, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
