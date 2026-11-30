package io.github.winplaybox.jsoncompat.jackson;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.winplaybox.jsoncompat.Codec;
import java.util.Objects;

/**
 * {@link Codec} backed by the application's own {@link ObjectMapper}, so checks exercise the real
 * configuration (modules, naming strategy, inclusion rules, polymorphic type handling).
 */
public final class JacksonCodec<T> implements Codec<T> {
    private final ObjectMapper mapper;
    private final JavaType type;

    private JacksonCodec(ObjectMapper mapper, JavaType type) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.type = type;
    }

    public static <T> JacksonCodec<T> of(ObjectMapper mapper, Class<T> type) {
        return new JacksonCodec<>(mapper, mapper.constructType(type));
    }

    public static <T> JacksonCodec<T> of(ObjectMapper mapper, TypeReference<T> type) {
        return new JacksonCodec<>(mapper, mapper.getTypeFactory().constructType(type));
    }

    @Override
    public T decode(String json) throws Exception {
        return mapper.readValue(json, type);
    }

    @Override
    public String encode(T value) throws Exception {
        return mapper.writerFor(type).writeValueAsString(value);
    }
}
