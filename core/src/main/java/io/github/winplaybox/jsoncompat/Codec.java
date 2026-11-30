package io.github.winplaybox.jsoncompat;

/** Serializer-independent adapter: implement it for any JSON library. */
public interface Codec<T> extends Decoder<T>, Encoder<T> {
    /** Combines a decoder and encoder. */
    static <T> Codec<T> of(Decoder<T> decoder, Encoder<T> encoder) {
        return new Codec<>() {
            @Override
            public T decode(String json) throws Exception {
                return decoder.decode(json);
            }

            @Override
            public String encode(T value) throws Exception {
                return encoder.encode(value);
            }
        };
    }
}
