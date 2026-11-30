package io.github.winplaybox.jsoncompat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class JsonDiffTest {
    private static List<String> diff(String exp, String act, CompatPolicy p) {
        return JsonDiff.compare(Json.parse(exp), Json.parse(act), p, "t").stream()
                .map(d -> d.code().id() + " " + d.path() + " " + d.expected() + " -> " + d.actual())
                .toList();
    }

    private static List<String> diff(String exp, String act) {
        return diff(exp, act, CompatPolicy.defaults());
    }

    @Test
    void ignoresKeyOrderButNotSemantics() {
        assertEquals(List.of(), diff("{\"a\":1,\"b\":[true,null]}", "{\"b\":[true,null],\"a\":1.0}"));
        assertEquals(List.of("JCT014 $.a number -> number"), diff("{\"a\":1}", "{\"a\":1.0}", CompatPolicy.builder().strictNumberFormat(true).build()));
        assertEquals(List.of("JCT004 $.a number -> number"), diff("{\"a\":0.1}", "{\"a\":0.10000000000000001}"));
    }

    @Test
    void reportsEveryBreakingCategory() {
        String exp = "{\"id\":1,\"email\":\"a@b.c\",\"age\":30,\"nick\":null,\"tags\":[\"x\",\"y\"],\"shape\":{\"type\":\"circle\",\"r\":1},\"weird key\":1}";
        String act = "{\"id\":\"1\",\"mail\":\"a@b.c\",\"age\":null,\"tags\":[\"x\"],\"shape\":{\"type\":\"Circle\",\"r\":1},\"opt\":null,\"weird key\":2}";
        assertEquals(List.of(
                "JCT005 $.age number -> null",
                "JCT001 $.email string(length 5) -> absent",
                "JCT003 $.id number -> string(length 1)",
                "JCT002 $.mail absent -> string(length 5)",
                "JCT005 $.nick null -> absent",
                "JCT005 $.opt absent -> null",
                "JCT007 $.shape.type string(length 6) -> string(length 6)",
                "JCT006 $.tags array(2) -> array(1)",
                "JCT004 $[\"weird key\"] number -> number"), diff(exp, act));
    }

    @Test
    void policyOptions() {
        var lenient = CompatPolicy.builder().allowAddedFields(true).nullEqualsAbsent(true).ignorePath("$.meta.*").ignorePath("$.items[*].id").ignorePath("$.debug**").build();
        assertEquals(List.of(), diff("{\"a\":null,\"meta\":{\"at\":1},\"items\":[{\"id\":1}]}", "{\"b\":2,\"meta\":{\"at\":2},\"items\":[{\"id\":2}],\"debug\":{\"x\":[1]}}", lenient));
        assertEquals(List.of("JCT004 $.items[0].v number -> number"), diff("{\"items\":[{\"id\":1,\"v\":1}]}", "{\"items\":[{\"id\":2,\"v\":2}]}", lenient));
        var custom = CompatPolicy.builder().discriminators("kind").build();
        assertEquals(List.of("JCT004 $.type string(length 1) -> string(length 1)"), diff("{\"type\":\"a\"}", "{\"type\":\"b\"}", custom));
    }

    @Test
    void valuesAreRedactedUnlessEnabled() {
        assertEquals(List.of("JCT004 $.secret string(length 6) -> string(length 6)"), diff("{\"secret\":\"hunter\"}", "{\"secret\":\"Hunter\"}"));
        assertEquals(List.of("JCT004 $.secret string \"hunter\" -> string \"Hunter\""), diff("{\"secret\":\"hunter\"}", "{\"secret\":\"Hunter\"}", CompatPolicy.builder().showValues(true).build()));
    }

    @Test
    void rootTypeChange() {
        assertEquals(List.of("JCT003 $ object(0 keys) -> array(0)"), diff("{}", "[]"));
    }
}
