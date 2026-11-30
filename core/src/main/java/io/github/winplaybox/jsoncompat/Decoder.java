package io.github.winplaybox.jsoncompat;

/** Reads JSON text with the application's real serializer configuration. */
@FunctionalInterface
public interface Decoder<T> {
    T decode(String json) throws Exception;
}
