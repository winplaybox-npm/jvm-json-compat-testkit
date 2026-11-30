package io.github.winplaybox.jsoncompat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Immutable JSON tree that keeps exact number text and distinguishes explicit null from absent keys. */
public sealed interface JsonValue {
    /** Value category used in diagnostics. */
    String kind();

    /** JSON object with keys in document order. */
    record JsonObject(Map<String, JsonValue> members) implements JsonValue {
        public JsonObject {
            members = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(members));
        }

        @Override
        public String kind() {
            return "object";
        }
    }

    /** JSON array. */
    record JsonArray(List<JsonValue> elements) implements JsonValue {
        public JsonArray {
            elements = List.copyOf(elements);
        }

        @Override
        public String kind() {
            return "array";
        }
    }

    /** JSON string. */
    record JsonString(String value) implements JsonValue {
        @Override
        public String kind() {
            return "string";
        }
    }

    /** JSON number; {@code text} is the exact source text, {@code value} its exact decimal value. */
    record JsonNumber(String text, BigDecimal value) implements JsonValue {
        @Override
        public String kind() {
            return "number";
        }
    }

    /** JSON boolean. */
    record JsonBoolean(boolean value) implements JsonValue {
        @Override
        public String kind() {
            return "boolean";
        }
    }

    /** Explicit JSON null. */
    record JsonNull() implements JsonValue {
        @Override
        public String kind() {
            return "null";
        }
    }
}
