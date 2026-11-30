package io.github.winplaybox.jsoncompat.jackson;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.winplaybox.jsoncompat.CompatPolicy;
import io.github.winplaybox.jsoncompat.Fixture;
import io.github.winplaybox.jsoncompat.Fixtures;
import io.github.winplaybox.jsoncompat.JsonCompat;
import io.github.winplaybox.jsoncompat.JsonCompatFailure;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JacksonCodecTest {
    enum Status { ACTIVE, SUSPENDED }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({@JsonSubTypes.Type(value = Card.class, name = "card"), @JsonSubTypes.Type(value = Bank.class, name = "bank")})
    sealed interface Payment permits Card, Bank {}

    record Card(String last4) implements Payment {}

    record Bank(String iban) implements Payment {}

    record Order(String id, BigDecimal total, Status status, Instant createdAt, Payment payment, String note) {}

    static ObjectMapper mapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .setDefaultPropertyInclusion(JsonInclude.Include.NON_NULL)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    static final JacksonCodec<Order> CODEC = JacksonCodec.of(mapper(), Order.class);

    static final Fixtures HISTORY = Fixtures.of(
            new Fixture("v1", "{\"id\":\"o1\",\"total\":19.990000000000000000001,\"status\":\"ACTIVE\",\"createdAt\":\"2024-01-02T03:04:05Z\",\"payment\":{\"type\":\"card\",\"last4\":\"4242\"}}"),
            new Fixture("v2", "{\"id\":\"o2\",\"total\":5,\"status\":\"SUSPENDED\",\"createdAt\":\"2025-06-01T00:00:00.123Z\",\"payment\":{\"type\":\"bank\",\"iban\":\"DE00\"},\"note\":\"\u00e9\u4e16\"}"));

    @TempDir
    Path root;

    @AfterEach
    void clear() {
        System.clearProperty(Fixtures.DIR_PROPERTY);
        System.clearProperty(JsonCompat.UPDATE_PROPERTY);
    }

    @Test
    void backwardReadWithRealMapperIsLossless() {
        JsonCompat.assertBackwardReadable("order", HISTORY, CODEC, CODEC, o -> assertEquals(o.id().equals("o1") ? new BigDecimal("19.990000000000000000001") : new BigDecimal("5"), o.total()), CompatPolicy.defaults());
    }

    @Test
    void removedEnumValueAndUnknownDiscriminatorFailToDecode() {
        var fixtures = Fixtures.of(new Fixture("v0", "{\"id\":\"o\",\"status\":\"DELETED\"}"), new Fixture("v1", "{\"id\":\"o\",\"payment\":{\"type\":\"paypal\"}}"));
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("order", fixtures, CODEC));
        assertEquals(List.of("JCT008", "JCT008"), f.diagnostics().stream().map(d -> d.code().id()).toList());
    }

    @Test
    void droppedFieldIsReportedWhenMapperIgnoresUnknownProperties() {
        var fixtures = Fixtures.of(new Fixture("v1", "{\"id\":\"o\",\"couponCode\":\"SAVE\"}"));
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertBackwardReadable("order", fixtures, CODEC, CODEC, null, CompatPolicy.defaults()));
        assertEquals("$.couponCode", f.diagnostics().get(0).path());
        assertEquals("JCT001", f.diagnostics().get(0).code().id());
    }

    @Test
    void stableEncodingCatchesRenamesInclusionAndDiscriminatorChanges() throws Exception {
        System.setProperty(Fixtures.DIR_PROPERTY, root.toString());
        var order = new Order("o1", new BigDecimal("10.50"), Status.ACTIVE, Instant.parse("2024-01-02T03:04:05Z"), new Card("4242"), null);
        Files.createDirectories(root.resolve("order"));
        Files.writeString(root.resolve("order/snapshot.json"), "{\"status\":\"ACTIVE\",\"id\":\"o1\",\"total\":10.50,\"createdAt\":\"2024-01-02T03:04:05Z\",\"payment\":{\"last4\":\"4242\",\"type\":\"card\"}}");
        JsonCompat.assertStableEncoding("order", order, CODEC);

        var always = JacksonCodec.of(mapper().setDefaultPropertyInclusion(JsonInclude.Include.ALWAYS), Order.class);
        var f = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertStableEncoding("order", order, always));
        assertEquals(List.of("JCT005 $.note"), f.diagnostics().stream().map(d -> d.code().id() + " " + d.path()).toList());

        var timestamps = JacksonCodec.of(mapper().enable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS), Order.class);
        var g = assertThrows(JsonCompatFailure.class, () -> JsonCompat.assertStableEncoding("order", order, timestamps));
        assertEquals("JCT003", g.diagnostics().get(0).code().id());
    }

    @Test
    void typeReferenceCodec() throws Exception {
        var codec = JacksonCodec.of(mapper(), new TypeReference<List<Payment>>() {});
        assertEquals(List.of(new Card("1"), new Bank("2")), codec.decode("[{\"type\":\"card\",\"last4\":\"1\"},{\"type\":\"bank\",\"iban\":\"2\"}]"));
        JsonCompat.assertBackwardReadable("payments", Fixtures.of(new Fixture("v1", "[{\"type\":\"card\",\"last4\":\"1\"}]")), codec, codec, null, CompatPolicy.defaults());
    }
}
