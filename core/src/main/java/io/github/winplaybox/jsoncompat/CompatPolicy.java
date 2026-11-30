package io.github.winplaybox.jsoncompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Contract-specific compatibility rules. Immutable; use {@link #builder()}.
 */
public final class CompatPolicy {
    private final boolean allowAddedFields;
    private final boolean nullEqualsAbsent;
    private final boolean strictNumberFormat;
    private final boolean showValues;
    private final boolean losslessRead;
    private final Set<String> discriminators;
    private final List<Pattern> ignored;
    private final List<String> ignoredGlobs;
    private final String minimumFixtureVersion;
    private final Json.Limits limits;

    private CompatPolicy(Builder b) {
        this.allowAddedFields = b.allowAddedFields;
        this.nullEqualsAbsent = b.nullEqualsAbsent;
        this.strictNumberFormat = b.strictNumberFormat;
        this.showValues = b.showValues;
        this.losslessRead = b.losslessRead;
        this.discriminators = Set.copyOf(b.discriminators);
        this.ignoredGlobs = List.copyOf(b.ignored);
        this.ignored = b.ignored.stream().map(CompatPolicy::globToRegex).toList();
        this.minimumFixtureVersion = b.minimumFixtureVersion;
        this.limits = b.limits;
    }

    /** Strict defaults: no added fields, null differs from absent, values redacted. */
    public static CompatPolicy defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean allowAddedFields() {
        return allowAddedFields;
    }

    public boolean nullEqualsAbsent() {
        return nullEqualsAbsent;
    }

    public boolean strictNumberFormat() {
        return strictNumberFormat;
    }

    public boolean showValues() {
        return showValues;
    }

    public boolean losslessRead() {
        return losslessRead;
    }

    public Set<String> discriminators() {
        return discriminators;
    }

    public List<String> ignoredPaths() {
        return ignoredGlobs;
    }

    public String minimumFixtureVersion() {
        return minimumFixtureVersion;
    }

    public Json.Limits limits() {
        return limits;
    }

    boolean isIgnored(String path) {
        for (Pattern p : ignored) {
            if (p.matcher(path).matches()) {
                return true;
            }
        }
        return false;
    }

    /** {@code *} matches one key or index, {@code **} any suffix. */
    private static Pattern globToRegex(String glob) {
        StringBuilder re = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (c == '*' && i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                re.append(".*");
                i++;
            } else if (c == '*') {
                re.append("[^.\\[\\]]*");
            } else {
                re.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(re.toString());
    }

    /** Builder for {@link CompatPolicy}. */
    public static final class Builder {
        private boolean allowAddedFields;
        private boolean nullEqualsAbsent;
        private boolean strictNumberFormat;
        private boolean showValues;
        private boolean losslessRead = true;
        private Set<String> discriminators = Set.of("type", "@type", "kind", "_type", "@class");
        private final List<String> ignored = new ArrayList<>();
        private String minimumFixtureVersion;
        private Json.Limits limits = Json.Limits.DEFAULT;

        private Builder() {}

        /** Treat new fields in the current encoding as compatible (readers that ignore unknown fields). */
        public Builder allowAddedFields(boolean v) {
            this.allowAddedFields = v;
            return this;
        }

        /** Treat an explicit {@code null} and an absent key as equivalent. Off by default. */
        public Builder nullEqualsAbsent(boolean v) {
            this.nullEqualsAbsent = v;
            return this;
        }

        /** Report {@code 1.0} vs {@code 1} as a change even though the values are numerically equal. */
        public Builder strictNumberFormat(boolean v) {
            this.strictNumberFormat = v;
            return this;
        }

        /** Include fixture values in diagnostics. Off by default so CI logs show only types and sizes. */
        public Builder showValues(boolean v) {
            this.showValues = v;
            return this;
        }

        /**
         * When an encoder is supplied to a backward-read check, re-encode each decoded fixture and report
         * fields that were silently dropped. On by default.
         */
        public Builder losslessRead(boolean v) {
            this.losslessRead = v;
            return this;
        }

        /** Keys whose string values select a polymorphic subtype. */
        public Builder discriminators(String... keys) {
            this.discriminators = Set.of(keys);
            return this;
        }

        /** Paths to skip, e.g. {@code $.meta.generatedAt} or {@code $.items[*].id} or {@code $.debug**}. */
        public Builder ignorePath(String glob) {
            this.ignored.add(glob);
            return this;
        }

        /** Fixtures with an older version are outside the support window and are skipped (and listed). */
        public Builder minimumFixtureVersion(String version) {
            this.minimumFixtureVersion = version;
            return this;
        }

        public Builder limits(Json.Limits limits) {
            this.limits = limits;
            return this;
        }

        public CompatPolicy build() {
            return new CompatPolicy(this);
        }
    }
}
