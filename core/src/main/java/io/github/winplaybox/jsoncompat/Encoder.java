package io.github.winplaybox.jsoncompat;

/** Writes JSON text with the application's real serializer configuration. */
@FunctionalInterface
public interface Encoder<T> {
    String encode(T value) throws Exception;
}
