package ru.visualms.spi.intake;

import java.time.LocalDate;

/**
 * The days a run reads, {@code from..to} inclusive; both null — the stream is not bound to dates. Since 1.5
 */
public record Period(LocalDate from, LocalDate to) {

    public static final Period NONE = new Period(null, null);

    public Period {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("a period has both ends or none");
        }
        if (from != null && from.isAfter(to)) {
            throw new IllegalArgumentException("a period starts before it ends: " + from + ".." + to);
        }
    }

    public boolean dated() {
        return from != null;
    }

    public boolean contains(LocalDate day) {
        return dated() && day != null && !day.isBefore(from) && !day.isAfter(to);
    }
}
