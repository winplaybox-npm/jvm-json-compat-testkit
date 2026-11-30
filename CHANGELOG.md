# Changelog

## 0.1.0

- Initial release of `jvm-json-compat-testkit` (core), `-jackson` and `-kotlinx` adapters.
- `JsonCompat.assertBackwardReadable`, `assertStableEncoding` and `assertForwardReadable`, with optional lossless-read and per-fixture verification.
- Strict, bounded JSON parser that keeps exact number text and distinguishes explicit null from absent keys; canonical snapshot format.
- Stable diagnostic codes JCT001-JCT015 with JSON paths; values redacted by default.
- Snapshots are only written with `JSONCOMPAT_UPDATE=true`; fixtures are never modified.
