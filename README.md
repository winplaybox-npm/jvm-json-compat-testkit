# jvm-json-compat-testkit

[![CI](https://github.com/winplaybox-npm/jvm-json-compat-testkit/actions/workflows/ci.yml/badge.svg)](https://github.com/winplaybox-npm/jvm-json-compat-testkit/actions/workflows/ci.yml)

Test kit for Java and Kotlin projects. It proves that your **real serializer configuration** still reads historical JSON payloads and still writes the approved wire format, so a model refactor cannot silently break persisted data or a public API.

- **Backward read:** every historical fixture still decodes. Optionally, the kit re-encodes each value and reports fields that were silently dropped.
- **Stable encoding:** current output matches an approved snapshot semantically. Key order is ignored, but number, null and type semantics are kept.
- **Forward read:** payloads written by the current release still decode with a legacy decoder.
- Every problem has a stable code and a JSON path. Values are redacted by default.
- Runs in-process and offline. It never modifies fixtures and only writes snapshots when you ask it to.

japicmp and Revapi check binary API compatibility, and JSON Schema validators check documents against a schema. This kit tests the JSON your application actually produces and accepts.

## Install (test scope)

| Module | Artifact |
| --- | --- |
| Core, serializer-independent | `io.github.winplaybox-npm:jvm-json-compat-testkit:0.1.0` |
| Jackson 2.x adapter | `io.github.winplaybox-npm:jvm-json-compat-testkit-jackson:0.1.0` |
| kotlinx.serialization adapter | `io.github.winplaybox-npm:jvm-json-compat-testkit-kotlinx:0.1.0` |

```kotlin
dependencies {
    testImplementation("io.github.winplaybox-npm:jvm-json-compat-testkit-jackson:0.1.0")
}
```

```xml
<dependency>
  <groupId>io.github.winplaybox-npm</groupId>
  <artifactId>jvm-json-compat-testkit-jackson</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

The adapters declare Jackson and kotlinx.serialization as `compileOnly`, so you keep your own version. It requires JDK 17+, and works with JUnit 5/6, kotlin.test, or any framework that reports `AssertionError`.

## Fixture layout

```text
src/test/resources/json-compat/
  order/
    fixtures/v1.json      # payloads exactly as they were persisted or sent
    fixtures/v2.json
    snapshot.json         # approved current encoding (canonical, sorted keys)
```

Versions sort naturally (`v2 < v10`, `1.9 < 1.10`). The root is relative to the module directory, and you can change it with `-Djsoncompat.dir=...`.

## Java + Jackson

```java
static final JacksonCodec<Order> CODEC = JacksonCodec.of(AppJson.mapper(), Order.class);

@Test void oldOrdersStillRead() {
    JsonCompat.assertBackwardReadable("order", Fixtures.load("order"), CODEC, CODEC,
        order -> assertNotNull(order.status()), CompatPolicy.defaults());
}

@Test void wireFormatIsStable() {
    JsonCompat.assertStableEncoding("order", sampleOrder(), CODEC);
}
```

## Kotlin + kotlinx.serialization

```kotlin
private val codec = kotlinxCodec<Event>(AppJson)   // your configured Json instance

@Test fun oldEventsStillRead() = JsonCompat.assertBackwardReadable("event", codec)

@Test fun wireFormatIsStable() = JsonCompat.assertStableEncoding("event", Signup("a") as Event, codec)

@Test fun v1ConsumersCanReadUs() = JsonCompat.assertForwardReadable("event", Signup("a") as Event, codec, legacyV1Codec)
```

To add another serializer (Moshi, Gson, ...), implement `Codec<T>` (`decode(String)` and `encode(T)`), or use `Codec.of(decoder, encoder)`.

## Failure output

```text
JSON compatibility failure: stable encoding for contract 'order' (3 problems)
  [JCT001 FIELD_REMOVED] snapshot $.email: expected string(length 11), actual absent (field removed or renamed)
  [JCT002 FIELD_ADDED] snapshot $.mail: expected absent, actual string(length 11) (field not present in the reference)
  [JCT007 DISCRIMINATOR_CHANGED] snapshot $.payment.type: expected string(length 4), actual string(length 6) (polymorphic type marker changed)
```

`JsonCompatFailure.diagnostics()` returns the structured list: code, source (fixture version or `snapshot`), path, expected, actual and message.

| Code | Name | Meaning |
| --- | --- | --- |
| JCT001 | FIELD_REMOVED | Field missing (removed/renamed, or dropped on read) |
| JCT002 | FIELD_ADDED | New field in the encoding |
| JCT003 | TYPE_CHANGED | Value category changed (e.g. string to number) |
| JCT004 | VALUE_CHANGED | Same type, different value (includes enum values) |
| JCT005 | NULL_CHANGED | Null vs absent vs value changed |
| JCT006 | ARRAY_LENGTH_CHANGED | Array length differs |
| JCT007 | DISCRIMINATOR_CHANGED | Polymorphic type marker changed |
| JCT008 | DECODE_FAILED | Decoder threw (removed enum constant, missing required field, unknown subtype, ...) |
| JCT009 | ENCODE_FAILED | Encoder threw |
| JCT010 | MALFORMED_JSON | Fixture or output is not valid JSON (includes duplicate keys) |
| JCT011 | LIMIT_EXCEEDED | Payload over the size or depth limit |
| JCT012 | SNAPSHOT_MISSING | No approved snapshot yet |
| JCT013 | NO_FIXTURES | No fixtures in the support window |
| JCT014 | NUMBER_FORMAT_CHANGED | `1.0` vs `1` (only with `strictNumberFormat`) |
| JCT015 | VERIFICATION_FAILED | Your per-fixture verifier failed |

Codes are stable and never reused. For decode and encode failures only the exception type is reported, because exception messages often echo payload values.

## Compatibility policy

```java
CompatPolicy.builder()
    .allowAddedFields(true)          // readers ignore unknown fields, so additions are fine
    .nullEqualsAbsent(false)         // default: explicit null and absent key are different
    .strictNumberFormat(false)       // default: 1.0 == 1, but 0.1 != 0.10000000000000001
    .discriminators("type", "@type") // keys treated as polymorphic markers
    .ignorePath("$.meta.generatedAt").ignorePath("$.items[*].id").ignorePath("$.debug**")
    .minimumFixtureVersion("v3")     // deprecation window: older fixtures are skipped
    .losslessRead(true)              // re-encode decoded fixtures when an encoder is passed
    .showValues(false)               // default: diagnostics show only types and lengths
    .limits(new Json.Limits(1 << 20, 64))
    .build();
```

## Snapshot review workflow

1. Ordinary test runs never write files. A missing or different snapshot fails the test.
2. To approve a change, run `JSONCOMPAT_UPDATE=true ./gradlew test` (or `mvn test`). The kit writes `snapshot.json` in canonical form and prints every difference.
3. Review `git diff` and commit the snapshot with the code change.
4. When you release, copy the payload into `fixtures/vN.json`. Fixtures are never rewritten by the kit.

If you use Gradle with `-Djsoncompat.update=true`, forward the property to the test JVM: `tasks.test { systemProperty("jsoncompat.update", System.getProperty("jsoncompat.update")) }`. The environment variable needs no setup.

## Backward vs forward compatibility

- **Backward** (new code reads old data): use `assertBackwardReadable` with historical fixtures. This covers stored payloads, queues, caches and old clients calling a new server.
- **Forward** (old code reads new data): use `assertForwardReadable` with the previous release's decoder, for example the previous model classes in a test source set. This covers rolling deploys and consumers that upgrade later.
- **Wire format**: use `assertStableEncoding`. This covers public APIs and contracts other teams parse.

## Security

- Fixtures are parsed by a strict, bounded parser (1 MiB, depth 64 by default) that rejects duplicate keys. Type names in payloads are never used to load classes. Polymorphism is handled only by your serializer configuration.
- No network access, no telemetry and no Java native deserialization.
- Fixtures must not contain production secrets or personal data. Use synthetic payloads with the same shape.
- Diagnostics are plain text with codes, and do not rely on color.

## Versioning

Semantic versioning. Supported: JDK 17/21/25, Jackson 2.x and kotlinx.serialization 1.x. A Jackson 3 adapter can be added as a separate module.

## License

MIT
