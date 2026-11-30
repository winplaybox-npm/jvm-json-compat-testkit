package io.github.winplaybox.jsoncompat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Fixture layout on disk:
 *
 * <pre>
 * src/test/resources/json-compat/&lt;contractId&gt;/fixtures/v1.json
 * src/test/resources/json-compat/&lt;contractId&gt;/fixtures/v2.json
 * src/test/resources/json-compat/&lt;contractId&gt;/snapshot.json
 * </pre>
 *
 * <p>The root defaults to {@code src/test/resources/json-compat} relative to the working directory (the
 * module directory under Gradle and Maven) and can be changed with the {@code jsoncompat.dir} system property.
 */
public final class Fixtures {
    /** System property naming the fixture root directory. */
    public static final String DIR_PROPERTY = "jsoncompat.dir";

    private static final Pattern CONTRACT_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");
    private static final Pattern CHUNK = Pattern.compile("\\d+|\\D+");

    private final List<Fixture> fixtures;

    private Fixtures(List<Fixture> fixtures) {
        List<Fixture> sorted = new ArrayList<>(fixtures);
        sorted.sort(Comparator.comparing(Fixture::version, Fixtures::compareVersions));
        this.fixtures = Collections.unmodifiableList(sorted);
    }

    public static Fixtures of(Fixture... fixtures) {
        return new Fixtures(List.of(fixtures));
    }

    public static Fixtures of(List<Fixture> fixtures) {
        return new Fixtures(fixtures);
    }

    /** All {@code *.json} files in {@code <root>/<contractId>/fixtures}; the file name without extension is the version. */
    public static Fixtures load(String contractId) {
        return fromDirectory(contractDir(contractId).resolve("fixtures"));
    }

    public static Fixtures fromDirectory(Path dir) {
        if (!Files.isDirectory(dir)) {
            return new Fixtures(List.of());
        }
        List<Fixture> list = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                if (Files.isSymbolicLink(f) || !Files.isRegularFile(f)) {
                    continue;
                }
                String name = f.getFileName().toString();
                list.add(new Fixture(name.substring(0, name.length() - 5), Files.readString(f, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Fixtures(list);
    }

    public List<Fixture> list() {
        return fixtures;
    }

    static Path root() {
        return Path.of(System.getProperty(DIR_PROPERTY, "src/test/resources/json-compat"));
    }

    static Path contractDir(String contractId) {
        if (!CONTRACT_ID.matcher(contractId).matches()) {
            throw new IllegalArgumentException("contractId must match " + CONTRACT_ID.pattern() + ": " + contractId);
        }
        return root().resolve(contractId);
    }

    /** Natural order: {@code v2 < v10}, {@code 1.9 < 1.10}. */
    public static int compareVersions(String a, String b) {
        Matcher ma = CHUNK.matcher(a);
        Matcher mb = CHUNK.matcher(b);
        while (true) {
            boolean ha = ma.find();
            boolean hb = mb.find();
            if (!ha || !hb) {
                return Boolean.compare(ha, hb);
            }
            String x = ma.group();
            String y = mb.group();
            int c;
            if (Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0))) {
                c = new java.math.BigInteger(x).compareTo(new java.math.BigInteger(y));
            } else {
                c = x.compareTo(y);
            }
            if (c != 0) {
                return c;
            }
        }
    }
}
