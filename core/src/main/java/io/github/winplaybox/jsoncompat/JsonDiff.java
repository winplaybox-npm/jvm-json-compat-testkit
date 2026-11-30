package io.github.winplaybox.jsoncompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Semantic JSON comparison: object key order is ignored; number, null and type semantics are kept. */
public final class JsonDiff {
    private static final Pattern SIMPLE_KEY = Pattern.compile("[A-Za-z_$][A-Za-z0-9_$]*");

    private final CompatPolicy policy;
    private final String source;
    private final List<Diagnostic> out = new ArrayList<>();

    private JsonDiff(CompatPolicy policy, String source) {
        this.policy = policy;
        this.source = source;
    }

    /** Compares {@code expected} (the reference) with {@code actual} (the current output). */
    public static List<Diagnostic> compare(JsonValue expected, JsonValue actual, CompatPolicy policy, String source) {
        JsonDiff d = new JsonDiff(policy, source);
        d.diff("$", expected, actual, null);
        return List.copyOf(d.out);
    }

    private void diff(String path, JsonValue exp, JsonValue act, String key) {
        if (policy.isIgnored(path)) {
            return;
        }
        if (exp instanceof JsonValue.JsonObject eo && act instanceof JsonValue.JsonObject ao) {
            TreeSet<String> keys = new TreeSet<>(eo.members().keySet());
            keys.addAll(ao.members().keySet());
            for (String k : keys) {
                String p = child(path, k);
                if (policy.isIgnored(p)) {
                    continue;
                }
                JsonValue e = eo.members().get(k);
                JsonValue a = ao.members().get(k);
                if (e == null && a != null) {
                    if (a instanceof JsonValue.JsonNull) {
                        if (!policy.nullEqualsAbsent()) {
                            add(Code.NULL_CHANGED, p, "absent", "null", "absent key is now written as explicit null");
                        }
                    } else if (!policy.allowAddedFields()) {
                        add(Code.FIELD_ADDED, p, "absent", describe(a), "field not present in the reference");
                    }
                } else if (e != null && a == null) {
                    if (e instanceof JsonValue.JsonNull) {
                        if (!policy.nullEqualsAbsent()) {
                            add(Code.NULL_CHANGED, p, "null", "absent", "explicit null is now omitted");
                        }
                    } else {
                        add(Code.FIELD_REMOVED, p, describe(e), "absent", "field removed or renamed");
                    }
                } else if (e != null) {
                    diff(p, e, a, k);
                }
            }
        } else if (exp instanceof JsonValue.JsonArray ea && act instanceof JsonValue.JsonArray aa) {
            int n = Math.min(ea.elements().size(), aa.elements().size());
            if (ea.elements().size() != aa.elements().size()) {
                add(Code.ARRAY_LENGTH_CHANGED, path, "array(" + ea.elements().size() + ")", "array(" + aa.elements().size() + ")", "");
            }
            for (int i = 0; i < n; i++) {
                diff(path + "[" + i + "]", ea.elements().get(i), aa.elements().get(i), null);
            }
        } else if (exp instanceof JsonValue.JsonNull || act instanceof JsonValue.JsonNull) {
            if (!(exp instanceof JsonValue.JsonNull && act instanceof JsonValue.JsonNull)) {
                add(Code.NULL_CHANGED, path, describe(exp), describe(act), "nullability changed");
            }
        } else if (!exp.kind().equals(act.kind())) {
            add(Code.TYPE_CHANGED, path, describe(exp), describe(act), "");
        } else if (exp instanceof JsonValue.JsonNumber en && act instanceof JsonValue.JsonNumber an) {
            if (en.value().compareTo(an.value()) != 0) {
                add(Code.VALUE_CHANGED, path, describe(exp), describe(act), "numeric value changed");
            } else if (policy.strictNumberFormat() && !en.text().equals(an.text())) {
                add(Code.NUMBER_FORMAT_CHANGED, path, describe(exp), describe(act), "same value, different number format");
            }
        } else if (!exp.equals(act)) {
            boolean disc = key != null && policy.discriminators().contains(key) && exp instanceof JsonValue.JsonString;
            add(disc ? Code.DISCRIMINATOR_CHANGED : Code.VALUE_CHANGED, path, describe(exp), describe(act),
                    disc ? "polymorphic type marker changed" : "value changed");
        }
    }

    private void add(Code code, String path, String expected, String actual, String message) {
        out.add(new Diagnostic(code, source, path, expected, actual, message));
    }

    String describe(JsonValue v) {
        return describe(v, policy.showValues());
    }

    static String describe(JsonValue v, boolean showValues) {
        if (v instanceof JsonValue.JsonObject o) {
            return "object(" + o.members().size() + " keys)";
        }
        if (v instanceof JsonValue.JsonArray a) {
            return "array(" + a.elements().size() + ")";
        }
        if (v instanceof JsonValue.JsonNull) {
            return "null";
        }
        if (!showValues) {
            if (v instanceof JsonValue.JsonString s) {
                return "string(length " + s.value().length() + ")";
            }
            return v.kind();
        }
        if (v instanceof JsonValue.JsonString s) {
            StringBuilder sb = new StringBuilder("string ");
            Json.quote(sb, s.value());
            return sb.toString();
        }
        if (v instanceof JsonValue.JsonNumber n) {
            return "number " + n.text();
        }
        return "boolean " + ((JsonValue.JsonBoolean) v).value();
    }

    static String child(String path, String key) {
        if (SIMPLE_KEY.matcher(key).matches()) {
            return path + "." + key;
        }
        StringBuilder sb = new StringBuilder(path).append('[');
        Json.quote(sb, key);
        return sb.append(']').toString();
    }

    static Map<String, JsonValue> members(JsonValue v) {
        return v instanceof JsonValue.JsonObject o ? o.members() : Map.of();
    }
}
