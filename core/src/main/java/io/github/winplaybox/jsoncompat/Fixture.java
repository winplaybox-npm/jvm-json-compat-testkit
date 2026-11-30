package io.github.winplaybox.jsoncompat;

import java.util.Objects;

/**
 * A historical JSON payload.
 *
 * @param version label such as {@code v1} or {@code 2024-03}; fixtures are ordered by natural version order
 * @param json    raw JSON text exactly as it was persisted or sent
 */
public record Fixture(String version, String json) {
    public Fixture {
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(json, "json");
    }
}
