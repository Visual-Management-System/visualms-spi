package ru.visualms.spi.intake;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.DateTimeException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A raw record of the core's store, given to {@code translate}. The readers take a path of keys through nested
 * objects, {@code Контрагент.ИНН}; a missing key on the way gives null. Since 1.5
 *
 * @param day     the date it was put with; null for a dictionary
 * @param payload as it was put: maps, lists, {@code String}, {@code BigDecimal}, {@code Boolean}, null
 */
public record RawRecord(String stream, String key, LocalDate day, Map<String, Object> payload) {

    private static final Pattern MS_DATE = Pattern.compile("/Date\\((-?\\d+)([+-]\\d+)?\\)/");

    public RawRecord {
        Objects.requireNonNull(stream, "stream");
        Objects.requireNonNull(key, "key");
        payload = payload == null ? Map.of() : payload;
    }

    /** The value at the path; null — none. */
    public Object get(String path) {
        Object v = payload;
        for (String part : path.split("\\.")) {
            if (!(v instanceof Map<?, ?> m)) {
                return null;
            }
            v = m.get(part);
        }
        return v;
    }

    /** Text; numbers and booleans as text, blank as null. */
    public String string(String path) {
        Object v = get(path);
        if (v == null || v instanceof Map || v instanceof List) {
            return null;
        }
        String s = v instanceof BigDecimal d ? d.toPlainString() : v.toString();
        return s.isBlank() ? null : s;
    }

    public BigDecimal decimal(String path) {
        Object v = get(path);
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal d) {
            return d;
        }
        if (v instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String s = string(path);
        try {
            return s == null ? null : new BigDecimal(s.trim().replace(" ", "").replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IntakeException("«" + path + "» не число: " + s);
        }
    }

    public Boolean bool(String path) {
        Object v = get(path);
        if (v == null) {
            return null;
        }
        return v instanceof Boolean b ? b : Boolean.parseBoolean(v.toString().trim());
    }

    /**
     * A date from {@code 2025-03-01}, {@code 2025-03-01T00:00:00} (1С OData), {@code /Date(1740787200000)/} (OData v2)
     * or {@code 01.03.2025}; 1С's empty date {@code 0001-01-01} is null.
     */
    public LocalDate date(String path) {
        String s = string(path);
        if (s == null) {
            return null;
        }
        LocalDate d = parseDate(s.trim());
        if (d == null) {
            throw new IntakeException("«" + path + "» не дата: " + s);
        }
        return d.getYear() <= 1 ? null : d;
    }

    /** The list at the path, its object items only (rows of a document's table part). */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> rows(String path) {
        Object v = get(path);
        if (!(v instanceof List<?> l)) {
            return List.of();
        }
        return l.stream().filter(Map.class::isInstance).map(i -> (Map<String, Object>) i).toList();
    }

    /** The same readers over a nested object: a row of {@link #rows(String)}. */
    public static RawRecord of(RawRecord parent, Map<String, Object> nested) {
        return new RawRecord(parent.stream, parent.key, parent.day, nested);
    }

    static LocalDate parseDate(String s) {
        Matcher ms = MS_DATE.matcher(s);
        if (ms.matches()) {
            return Instant.ofEpochMilli(Long.parseLong(ms.group(1))).atOffset(ZoneOffset.UTC).toLocalDate();
        }
        try {
            if (s.length() == 10 && s.charAt(2) == '.') {
                return LocalDate.of(Integer.parseInt(s.substring(6)), Integer.parseInt(s.substring(3, 5)),
                        Integer.parseInt(s.substring(0, 2)));
            }
            if (s.length() > 10 && s.charAt(10) == 'T') {
                return LocalDateTime.parse(s.length() > 19 ? s.substring(0, 19) : s).toLocalDate();
            }
            return LocalDate.parse(s);
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }
}
