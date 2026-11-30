package io.github.winplaybox.jsoncompat;

/**
 * One compatibility problem.
 *
 * @param code     stable code
 * @param source   fixture version, {@code snapshot} or {@code legacy-decoder}
 * @param path     JSON path such as {@code $.items[0].type}, or {@code $} for the whole document
 * @param expected value category (and value, when values are shown) on the reference side
 * @param actual   value category (and value, when values are shown) on the current side
 * @param message  plain-language explanation
 */
public record Diagnostic(Code code, String source, String path, String expected, String actual, String message) {
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(code.id()).append(' ').append(code.name()).append("] ").append(source).append(' ').append(path);
        if (expected != null || actual != null) {
            sb.append(": expected ").append(expected == null ? "-" : expected).append(", actual ").append(actual == null ? "-" : actual);
        }
        if (message != null && !message.isEmpty()) {
            sb.append(" (").append(message).append(')');
        }
        return sb.toString();
    }
}
