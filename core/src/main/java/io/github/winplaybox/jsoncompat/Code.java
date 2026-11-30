package io.github.winplaybox.jsoncompat;

/** Stable diagnostic codes. Codes are never renumbered or reused. */
public enum Code {
    FIELD_REMOVED("JCT001"),
    FIELD_ADDED("JCT002"),
    TYPE_CHANGED("JCT003"),
    VALUE_CHANGED("JCT004"),
    NULL_CHANGED("JCT005"),
    ARRAY_LENGTH_CHANGED("JCT006"),
    DISCRIMINATOR_CHANGED("JCT007"),
    DECODE_FAILED("JCT008"),
    ENCODE_FAILED("JCT009"),
    MALFORMED_JSON("JCT010"),
    LIMIT_EXCEEDED("JCT011"),
    SNAPSHOT_MISSING("JCT012"),
    NO_FIXTURES("JCT013"),
    NUMBER_FORMAT_CHANGED("JCT014"),
    VERIFICATION_FAILED("JCT015");

    private final String id;

    Code(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
