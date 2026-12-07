package ru.visualms.spi.intake;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A target of the core as it describes it: the fields a submission may carry, the conditions the core can find an
 * entity by, the references to other targets. The core owns the list; a new target, field or condition comes with a
 * newer core, not a newer SPI. Since 1.5
 *
 * @param code    {@code accrual}, {@code payment}, {@code lease}, {@code lessee}…
 * @param matches the conditions in no particular order; a submission lists those it uses in its own order
 */
public record TargetInfo(String code, String title, List<Field> fields, List<Condition> matches, List<RefInfo> refs) {

    public TargetInfo {
        Objects.requireNonNull(code, "code");
        fields = List.copyOf(fields);
        matches = List.copyOf(matches);
        refs = refs == null ? List.of() : List.copyOf(refs);
    }

    public enum Type { STRING, INTEGER, DECIMAL, DATE, BOOLEAN }

    /**
     * @param money the field is a sum: hidden from those without the finance rights, also in raw data
     */
    public record Field(String code, String title, Type type, boolean required, boolean money) {
    }

    /** A condition, e.g. {@code number+date} with the parameters {@code number}, {@code date}. */
    public record Condition(String code, String title, List<Field> params) {

        public Condition {
            params = List.copyOf(params);
        }
    }

    /** A field that refers to a record of another target ({@code lease} of an accrual → {@code lease}). */
    public record RefInfo(String field, String target, boolean required) {
    }

    public Optional<Field> field(String code) {
        return fields.stream().filter(f -> f.code().equals(code)).findFirst();
    }

    public Optional<Condition> condition(String code) {
        return matches.stream().filter(c -> c.code().equals(code)).findFirst();
    }
}
