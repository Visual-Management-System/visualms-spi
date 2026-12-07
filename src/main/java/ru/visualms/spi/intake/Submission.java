package ru.visualms.spi.intake;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A record of a target, described by the plugin in full: the core runs no search for it during translation. The core
 * first looks for the entity linked to this key earlier (by an approval or a manual link), then tries the conditions
 * in their order: the first one that finds exactly one entity wins; none — the record is new or unmatched; several —
 * ambiguous, a person chooses. Since 1.5
 *
 * <pre>{@code
 * Submission.of("accrual", "act:" + ref + ":" + line)
 *     .field("date", date).field("amount", amount).field("vat", vat).field("kind", kind)
 *     .ref("lease", "contract:" + contractRef,
 *          Match.of("number+date", Map.of("number", number, "date", contractDate)),
 *          Match.of("lesseeInn+number", Map.of("inn", inn, "number", number)),
 *          Match.of("singleActiveByLesseeInn", Map.of("inn", inn)))
 *     .build();
 * }</pre>
 *
 * @param target a target the plugin declared ({@link TargetUse})
 * @param key    the plugin's key of the record, stable between runs and unique within the instance and target, at most
 *               256 characters; the core links it to its entity
 * @param fields by the {@link TargetInfo target's} field codes: {@code String}, {@code Long}, {@code BigDecimal},
 *               {@code LocalDate}, {@code Boolean}, null
 * @param match  the conditions to find the entity of this record, in order
 * @param refs   references to records of other targets
 */
public record Submission(String target, String key, Map<String, Object> fields, List<Match> match, List<Ref> refs) {

    public Submission {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(key, "key");
        if (key.isBlank() || key.length() > 256) {
            throw new IllegalArgumentException("a key is 1–256 characters");
        }
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        fields.values().forEach(Submission::checkValue);
        match = List.copyOf(match);
        refs = List.copyOf(refs);
    }

    public static Builder of(String target, String key) {
        return new Builder(target, key);
    }

    /** A condition of the target's list with its parameters (by the condition's parameter codes). */
    public record Match(String condition, Map<String, Object> params) {

        public Match {
            Objects.requireNonNull(condition, "condition");
            params = Collections.unmodifiableMap(new LinkedHashMap<>(params));
            params.values().forEach(Submission::checkValue);
        }

        public static Match of(String condition, Map<String, Object> params) {
            return new Match(condition, params);
        }
    }

    /**
     * A reference: the field of this record points to a record of another target — by the plugin's own key of that
     * record (submitted by this or an earlier run), else by the fallback conditions. A record whose required
     * reference is not resolved waits: it is approved together with or after the record it needs.
     */
    public record Ref(String field, String target, String key, List<Match> fallback) {

        public Ref {
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(target, "target");
            if (key == null && (fallback == null || fallback.isEmpty())) {
                throw new IllegalArgumentException("a reference «" + field + "» needs a key or conditions");
            }
            fallback = fallback == null ? List.of() : List.copyOf(fallback);
        }
    }

    public static final class Builder {

        private final String target;
        private final String key;
        private final Map<String, Object> fields = new LinkedHashMap<>();
        private final List<Match> match = new ArrayList<>();
        private final List<Ref> refs = new ArrayList<>();

        private Builder(String target, String key) {
            this.target = target;
            this.key = key;
        }

        public Builder field(String code, Object value) {
            fields.put(code, normalize(value));
            return this;
        }

        public Builder match(String condition, Map<String, Object> params) {
            match.add(Match.of(condition, params));
            return this;
        }

        /** A reference to a record of {@code target}, the field named as the target. */
        public Builder ref(String target, String key, Match... fallback) {
            return refAs(target, target, key, fallback);
        }

        /** A reference held by a field named otherwise than its target ({@code landlord} → {@code lessor}). */
        public Builder refAs(String field, String target, String key, Match... fallback) {
            refs.add(new Ref(field, target, key, List.of(fallback)));
            return this;
        }

        public Submission build() {
            return new Submission(target, key, fields, match, refs);
        }
    }

    private static Object normalize(Object v) {
        if (v instanceof Integer || v instanceof Short || v instanceof Byte) {
            return ((Number) v).longValue();
        }
        return v;
    }

    private static void checkValue(Object v) {
        if (v == null || v instanceof String || v instanceof Long || v instanceof BigDecimal
                || v instanceof LocalDate || v instanceof Boolean) {
            return;
        }
        throw new IllegalArgumentException("a value is String, Long, BigDecimal, LocalDate or Boolean, not "
                + v.getClass().getSimpleName() + (v instanceof Double || v instanceof Float
                ? " (money is BigDecimal, never floating point)" : ""));
    }
}
