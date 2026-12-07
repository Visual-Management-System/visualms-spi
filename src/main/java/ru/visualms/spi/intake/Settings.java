package ru.visualms.spi.intake;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The values of an instance's settings as the plugin sees them: the instance's own value, else the chosen
 * {@link Preset}'s, else the {@link Setting}'s default. Blank counts as no value. Filled by the core. Since 1.5
 */
public interface Settings {

    /** The value as text; null — none. */
    String string(String key);

    /** The rows of a table setting; empty — none. */
    List<Map<String, String>> table(String key);

    /** The value; fails with a message for the administrator when there is none. */
    default String require(String key) {
        String v = string(key);
        if (v == null) {
            throw new IntakeException("не задана настройка «" + key + "»");
        }
        return v;
    }

    default String string(String key, String fallback) {
        String v = string(key);
        return v == null ? fallback : v;
    }

    default Integer integer(String key) {
        String v = string(key);
        try {
            return v == null ? null : Integer.valueOf(v.trim());
        } catch (NumberFormatException e) {
            throw new IntakeException("настройка «" + key + "» не целое число: " + v);
        }
    }

    default BigDecimal decimal(String key) {
        String v = string(key);
        try {
            return v == null ? null : new BigDecimal(v.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IntakeException("настройка «" + key + "» не число: " + v);
        }
    }

    default boolean bool(String key) {
        return Boolean.parseBoolean(string(key, "false").trim());
    }

    /**
     * A table setting read as a mapping: the value of {@code from} → the value of {@code to}, rows in their order,
     * rows with a blank {@code from} skipped.
     */
    default Map<String, String> mapping(String key, String from, String to) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Map<String, String> row : table(key)) {
            String k = row.get(from);
            if (k != null && !k.isBlank()) {
                m.putIfAbsent(k, row.get(to));
            }
        }
        return m;
    }
}
