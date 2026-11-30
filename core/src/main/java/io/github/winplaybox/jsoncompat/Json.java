package io.github.winplaybox.jsoncompat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Strict, bounded JSON parser and canonical writer. Never instantiates classes named in payloads. */
public final class Json {
    private final String src;
    private final Limits limits;
    private int pos;

    private Json(String src, Limits limits) {
        this.src = src;
        this.limits = limits;
    }

    /** Size and nesting limits applied to every fixture and encoded payload. */
    public record Limits(int maxChars, int maxDepth) {
        /** 1 MiB of text and 64 levels of nesting. */
        public static final Limits DEFAULT = new Limits(1 << 20, 64);

        public Limits {
            if (maxChars <= 0 || maxDepth <= 0) {
                throw new IllegalArgumentException("limits must be positive");
            }
        }
    }

    /** Thrown for malformed, duplicate-key or oversized JSON. */
    public static final class ParseException extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final boolean limit;

        ParseException(String message, boolean limit) {
            super(message);
            this.limit = limit;
        }

        /** True when a size or depth limit was exceeded. */
        public boolean isLimit() {
            return limit;
        }
    }

    public static JsonValue parse(String text) {
        return parse(text, Limits.DEFAULT);
    }

    public static JsonValue parse(String text, Limits limits) {
        if (text.length() > limits.maxChars()) {
            throw new ParseException("payload has " + text.length() + " chars, limit is " + limits.maxChars(), true);
        }
        Json p = new Json(text, limits);
        p.ws();
        JsonValue v = p.value(0);
        p.ws();
        if (p.pos != text.length()) {
            throw p.error("unexpected trailing content");
        }
        return v;
    }

    private ParseException error(String msg) {
        int line = 1;
        int col = 1;
        for (int i = 0; i < pos && i < src.length(); i++) {
            if (src.charAt(i) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new ParseException(msg + " at line " + line + " column " + col, false);
    }

    private void ws() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                pos++;
            } else {
                break;
            }
        }
    }

    private JsonValue value(int depth) {
        if (depth >= limits.maxDepth()) {
            throw new ParseException("nesting deeper than " + limits.maxDepth(), true);
        }
        if (pos >= src.length()) {
            throw error("unexpected end of input");
        }
        char c = src.charAt(pos);
        return switch (c) {
            case '{' -> object(depth);
            case '[' -> array(depth);
            case '"' -> new JsonValue.JsonString(string());
            case 't' -> literal("true", new JsonValue.JsonBoolean(true));
            case 'f' -> literal("false", new JsonValue.JsonBoolean(false));
            case 'n' -> literal("null", new JsonValue.JsonNull());
            default -> {
                if (c == '-' || (c >= '0' && c <= '9')) {
                    yield number();
                }
                throw error("unexpected character '" + c + "'");
            }
        };
    }

    private JsonValue literal(String word, JsonValue v) {
        if (!src.startsWith(word, pos)) {
            throw error("invalid literal");
        }
        pos += word.length();
        return v;
    }

    private JsonValue object(int depth) {
        pos++;
        Map<String, JsonValue> members = new LinkedHashMap<>();
        ws();
        if (peek() == '}') {
            pos++;
            return new JsonValue.JsonObject(members);
        }
        while (true) {
            ws();
            if (peek() != '"') {
                throw error("expected object key");
            }
            String key = string();
            if (members.containsKey(key)) {
                throw error("duplicate key \"" + key + "\"");
            }
            ws();
            expect(':');
            ws();
            members.put(key, value(depth + 1));
            ws();
            char c = next();
            if (c == '}') {
                return new JsonValue.JsonObject(members);
            }
            if (c != ',') {
                pos--;
                throw error("expected ',' or '}'");
            }
        }
    }

    private JsonValue array(int depth) {
        pos++;
        List<JsonValue> items = new ArrayList<>();
        ws();
        if (peek() == ']') {
            pos++;
            return new JsonValue.JsonArray(items);
        }
        while (true) {
            ws();
            items.add(value(depth + 1));
            ws();
            char c = next();
            if (c == ']') {
                return new JsonValue.JsonArray(items);
            }
            if (c != ',') {
                pos--;
                throw error("expected ',' or ']'");
            }
        }
    }

    private String string() {
        pos++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw error("unterminated string");
            }
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c < 0x20) {
                pos--;
                throw error("control character in string");
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            char e = next();
            switch (e) {
                case '"', '\\', '/' -> sb.append(e);
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (pos + 4 > src.length()) {
                        throw error("truncated unicode escape");
                    }
                    try {
                        sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw error("invalid unicode escape");
                    }
                    pos += 4;
                }
                default -> {
                    pos--;
                    throw error("invalid escape");
                }
            }
        }
    }

    private JsonValue number() {
        int start = pos;
        if (peek() == '-') {
            pos++;
        }
        if (peek() == '0') {
            pos++;
        } else if (Character.isDigit(peek())) {
            digits();
        } else {
            throw error("invalid number");
        }
        if (peek() == '.') {
            pos++;
            if (!Character.isDigit(peek())) {
                throw error("invalid number");
            }
            digits();
        }
        if (peek() == 'e' || peek() == 'E') {
            pos++;
            if (peek() == '+' || peek() == '-') {
                pos++;
            }
            if (!Character.isDigit(peek())) {
                throw error("invalid number");
            }
            digits();
        }
        String text = src.substring(start, pos);
        try {
            return new JsonValue.JsonNumber(text, new BigDecimal(text));
        } catch (NumberFormatException | ArithmeticException ex) {
            throw error("number out of range");
        }
    }

    private void digits() {
        while (pos < src.length() && src.charAt(pos) >= '0' && src.charAt(pos) <= '9') {
            pos++;
        }
    }

    private char peek() {
        return pos < src.length() ? src.charAt(pos) : '\0';
    }

    private char next() {
        if (pos >= src.length()) {
            throw error("unexpected end of input");
        }
        return src.charAt(pos++);
    }

    private void expect(char c) {
        if (peek() != c) {
            throw error("expected '" + c + "'");
        }
        pos++;
    }

    /** Canonical form: sorted keys, two-space indent, exact number text, trailing newline. */
    public static String canonical(JsonValue v) {
        StringBuilder sb = new StringBuilder();
        write(sb, v, 0);
        return sb.append('\n').toString();
    }

    private static void write(StringBuilder sb, JsonValue v, int indent) {
        if (v instanceof JsonValue.JsonObject o) {
            if (o.members().isEmpty()) {
                sb.append("{}");
                return;
            }
            sb.append("{\n");
            var sorted = new TreeMap<>(o.members());
            int i = 0;
            for (var e : sorted.entrySet()) {
                pad(sb, indent + 1);
                quote(sb, e.getKey());
                sb.append(": ");
                write(sb, e.getValue(), indent + 1);
                sb.append(++i < sorted.size() ? ",\n" : "\n");
            }
            pad(sb, indent);
            sb.append('}');
        } else if (v instanceof JsonValue.JsonArray a) {
            if (a.elements().isEmpty()) {
                sb.append("[]");
                return;
            }
            sb.append("[\n");
            for (int i = 0; i < a.elements().size(); i++) {
                pad(sb, indent + 1);
                write(sb, a.elements().get(i), indent + 1);
                sb.append(i + 1 < a.elements().size() ? ",\n" : "\n");
            }
            pad(sb, indent);
            sb.append(']');
        } else if (v instanceof JsonValue.JsonString s) {
            quote(sb, s.value());
        } else if (v instanceof JsonValue.JsonNumber n) {
            sb.append(n.text());
        } else if (v instanceof JsonValue.JsonBoolean b) {
            sb.append(b.value());
        } else {
            sb.append("null");
        }
    }

    private static void pad(StringBuilder sb, int n) {
        sb.append("  ".repeat(n));
    }

    static void quote(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        sb.append('"');
    }
}
