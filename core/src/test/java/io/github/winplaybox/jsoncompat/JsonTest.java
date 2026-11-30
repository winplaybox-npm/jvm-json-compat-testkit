package io.github.winplaybox.jsoncompat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void keepsNumberPrecisionUnicodeAndNull() {
        var v = (JsonValue.JsonObject) Json.parse("{\"n\": 0.1000000000000000055511151231257827, \"big\": 123456789012345678901234567890, \"s\": \"h\\u00e9llo \\ud83d\\ude00 \u4e16\", \"z\": null}");
        var n = (JsonValue.JsonNumber) v.members().get("n");
        assertEquals(new BigDecimal("0.1000000000000000055511151231257827"), n.value());
        assertEquals("123456789012345678901234567890", ((JsonValue.JsonNumber) v.members().get("big")).text());
        assertEquals("h\u00e9llo \ud83d\ude00 \u4e16", ((JsonValue.JsonString) v.members().get("s")).value());
        assertInstanceOf(JsonValue.JsonNull.class, v.members().get("z"));
        assertFalse(v.members().containsKey("absent"));
    }

    @Test
    void canonicalFormSortsKeysAndIsStable() {
        String a = Json.canonical(Json.parse("{\"b\":[1,2.50,{}],\"a\":{\"y\":true,\"x\":\"q\\\"\\n\"}}"));
        String b = Json.canonical(Json.parse("{ \"a\": {\"x\": \"q\\\"\\n\", \"y\": true}, \"b\": [1, 2.50, {}] }"));
        assertEquals(a, b);
        assertEquals("{\n  \"a\": {\n    \"x\": \"q\\\"\\n\",\n    \"y\": true\n  },\n  \"b\": [\n    1,\n    2.50,\n    {}\n  ]\n}\n", a);
        assertEquals(a, Json.canonical(Json.parse(a)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{\"a\":1,}", "[1 2]", "01", "1.", "-", "\"\\x\"", "tru", "{\"a\":1}x", "{\"a\":1,\"a\":2}", "\"\u0001\"", "{a:1}", "NaN"})
    void rejectsMalformed(String text) {
        var e = assertThrows(Json.ParseException.class, () -> Json.parse(text));
        assertFalse(e.isLimit());
    }

    @Test
    void enforcesLimits() {
        var deep = "[".repeat(65) + "]".repeat(65);
        assertTrue(assertThrows(Json.ParseException.class, () -> Json.parse(deep)).isLimit());
        Json.parse("[".repeat(64) + "]".repeat(64));
        var small = new Json.Limits(10, 5);
        assertTrue(assertThrows(Json.ParseException.class, () -> Json.parse("\"0123456789\"", small)).isLimit());
        assertThrows(IllegalArgumentException.class, () -> new Json.Limits(0, 1));
    }

    @Test
    void errorPositionIsReported() {
        var e = assertThrows(Json.ParseException.class, () -> Json.parse("{\n  \"a\": ?\n}"));
        assertTrue(e.getMessage().contains("line 2 column 8"), e.getMessage());
    }
}
