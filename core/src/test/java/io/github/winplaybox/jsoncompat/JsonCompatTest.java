package io.github.winplaybox.jsoncompat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonCompatTest {
    @TempDir
    Path root;

    /** A tiny hand-written codec standing in for a real serializer. */
    record User(String name, String email, int age) {}

    static final Decoder<User> DECODER = json -> {
        var o = ((JsonValue.JsonObject) Json.parse(json)).members();
        if (!(o.get("name") instanceof JsonValue.JsonString n)) {
            throw new IllegalArgumentException("name missing in " + json);
        }
        String email = o.get("email") instanceof JsonValue.JsonString e ? e.value() : "unknown";
        int age = o.get("age") instanceof JsonValue.JsonNumber a ? a.value().intValueExact() : 0;
        return new User(n.value(), email, age);
    };
    static final Encoder<User> ENCODER = u -> "{\"name\":\"" + u.name() + "\",\"email\":\"" + u.email() + "\",\"age\":" + u.age() + "}";

    @BeforeEach
    void setRoot() {
        System.setProperty(Fixtures.DIR_PROPERTY, root.toString());
    }

    @AfterEach
    void clear() {
        System.clearProperty(Fixtures.DIR_PROPERTY);
        System.clearProperty(JsonCompat.UPDATE_PROPERTY);
    }

    private static List<String> codes(JsonCompatFailure f) {
        return f.diagnostics().stream().map(d -> d.code().id() + " " + d.source() + " " + d.path()).toList();
    }

    @Test
    void readsMultipleHistoricalVersionsFromDisk() throws Exception {
        Path dir = Files.createDirectories(root.resolve("user/fixtures"));
        Files.writeString(dir.resolve("v1.json"), "{\"name\":\"a\"}");
        Files.writeString(dir.resolve("v10.json"), "{\"name\":\"a\",\"email\":\"x\",\"age\":3}");
        Files.writeString(dir.resolve("v2.json"), "{\"name\":\"a\",\"email\":\"x\"}");
        Files.writeString(dir.resolve("notes.txt"), "ignored");
        assertEquals(List.of("v1", "v2", "v10"), Fixtures.load("user").list().stream().map(Fixture::version).toList());
        JsonCompat.assertBackwardReadable("user", DECODER);
        var seen = new java.util.ArrayList<String>();
        JsonCompat.assertBackwardReadable("user", Fixtures.load("user"), DECODER, null, u -> seen.add(u.email()), CompatPolicy.defaults());
        assertEquals(List.of("unknown", "x", "x"), seen);
    }

    @Test
    void reportsDecodeFailuresMalformedAndLimitsWithoutLeakingValues() {
        var fixtures = Fixtures.of(new Fixture("v1", "{\"nick\":\"secret-token\"}"), new Fixture("v2", "{\"name\":"), new Fixture("v3", "[".repeat(80) + "]".repeat(80)));
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("user", fixtures, DECODER));
        assertEquals(List.of("JCT008 v1 $", "JCT010 v2 $", "JCT011 v3 $"), codes(f));
        assertFalse(f.getMessage().contains("secret-token"), f.getMessage());
        assertTrue(f.getMessage().contains("java.lang.IllegalArgumentException"));
    }

    @Test
    void losslessReadDetectsDroppedFieldsAndChangedDefaults() {
        var fixtures = Fixtures.of(new Fixture("v1", "{\"name\":\"a\",\"email\":\"x\",\"age\":1,\"legacyId\":7}"));
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("user", fixtures, DECODER, ENCODER, null, CompatPolicy.defaults()));
        assertEquals(List.of("JCT001 v1 $.legacyId"), codes(f));
        JsonCompat.assertBackwardReadable("user", fixtures, DECODER, ENCODER, null, CompatPolicy.builder().ignorePath("$.legacyId").build());
        JsonCompat.assertBackwardReadable("user", fixtures, DECODER, ENCODER, null, CompatPolicy.builder().losslessRead(false).build());
    }

    @Test
    void verifierFailuresAreReported() {
        var fixtures = Fixtures.of(new Fixture("v1", "{\"name\":\"a\"}"));
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("user", fixtures, DECODER, null, u -> {
            throw new AssertionError("age default");
        }, CompatPolicy.defaults()));
        assertEquals(List.of("JCT015 v1 $"), codes(f));
    }

    @Test
    void supportWindowAndEmptyFixtures() {
        var fixtures = Fixtures.of(new Fixture("v1", "{}"), new Fixture("v2", "{\"name\":\"a\"}"));
        JsonCompat.assertBackwardReadable("user", fixtures, DECODER, null, null, CompatPolicy.builder().minimumFixtureVersion("v2").build());
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("user", DECODER));
        assertEquals(List.of("JCT013 fixtures $"), codes(f));
        assertThrows(IllegalArgumentException.class, () -> Fixtures.load("../etc"));
    }

    @Test
    void stableEncodingNeedsExplicitUpdate() throws Exception {
        var user = new User("a", "x", 1);
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertStableEncoding("user", user, ENCODER));
        assertEquals(List.of("JCT012 snapshot $"), codes(f));
        assertFalse(Files.exists(root.resolve("user/snapshot.json")), "ordinary runs must not write snapshots");

        System.setProperty(JsonCompat.UPDATE_PROPERTY, "true");
        JsonCompat.assertStableEncoding("user", user, ENCODER);
        System.clearProperty(JsonCompat.UPDATE_PROPERTY);
        Path snap = root.resolve("user/snapshot.json");
        assertEquals("{\n  \"age\": 1,\n  \"email\": \"x\",\n  \"name\": \"a\"\n}\n", Files.readString(snap));

        JsonCompat.assertStableEncoding("user", user, ENCODER);
        Encoder<User> renamed = u -> "{\"name\":\"" + u.name() + "\",\"mail\":\"" + u.email() + "\",\"age\":" + u.age() + "}";
        var g = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertStableEncoding("user", user, renamed));
        assertEquals(List.of("JCT001 snapshot $.email", "JCT002 snapshot $.mail"), codes(g));
        assertTrue(g.getMessage().startsWith("JSON compatibility failure: stable encoding for contract 'user' (2 problems)"));
        String before = Files.readString(snap);
        assertEquals(before, Files.readString(snap));

        System.setProperty(JsonCompat.UPDATE_PROPERTY, "true");
        JsonCompat.assertStableEncoding("user", user, renamed);
        assertTrue(Files.readString(snap).contains("\"mail\""));
    }

    @Test
    void forwardReadUsesLegacyDecoder() {
        var user = new User("a", "x", 1);
        Decoder<Map<String, JsonValue>> legacy = json -> {
            var m = ((JsonValue.JsonObject) Json.parse(json)).members();
            if (!m.containsKey("email")) {
                throw new IllegalStateException("legacy reader requires email");
            }
            return m;
        };
        JsonCompat.assertForwardReadable("user", user, ENCODER, legacy);
        Encoder<User> renamed = u -> "{\"name\":\"a\",\"mail\":\"x\"}";
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertForwardReadable("user", user, renamed, legacy));
        assertEquals(List.of("JCT008 legacy-decoder $"), codes(f));
        Encoder<User> broken = u -> {
            throw new java.io.IOException("boom");
        };
        assertEquals(List.of("JCT009 current-encoder $"), codes(assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertForwardReadable("user", user, broken, legacy))));
    }

    @Test
    void fixturesAreNeverModified() throws Exception {
        Path dir = Files.createDirectories(root.resolve("user/fixtures"));
        Path v1 = dir.resolve("v1.json");
        Files.writeString(v1, "{\"name\":\"a\",\"extra\":1}");
        var mtime = Files.getLastModifiedTime(v1);
        System.setProperty(JsonCompat.UPDATE_PROPERTY, "true");
        assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("user", Fixtures.load("user"), DECODER, ENCODER, null, CompatPolicy.defaults()));
        assertEquals("{\"name\":\"a\",\"extra\":1}", Files.readString(v1));
        assertEquals(mtime, Files.getLastModifiedTime(v1));
    }

    @Test
    void versionOrdering() {
        assertTrue(Fixtures.compareVersions("v2", "v10") < 0);
        assertTrue(Fixtures.compareVersions("1.9", "1.10") < 0);
        assertTrue(Fixtures.compareVersions("2024-03", "2024-11") < 0);
        assertEquals(0, Fixtures.compareVersions("v1", "v1"));
        assertTrue(Fixtures.compareVersions("v1", "v1.1") < 0);
    }
}
