package ru.visualms.spi.intake;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A setting of a plugin instance, edited by an administrator in the admin panel. The core stores only the values that
 * differ from the default and reads the default from the plugin every time: a newer default of an updated plugin
 * reaches the instances that kept it. A secret is stored encrypted and never shown again. Since 1.5
 *
 * @param key          stable, {@code [a-z][a-zA-Z0-9.]*}, e.g. {@code payments.entity}
 * @param title        the label in the form
 * @param description  the hint under the field; null — none
 * @param type         what the value is
 * @param defaultValue the default of a scalar setting, as text; null — none
 * @param defaultRows  the default rows of a {@link Type#TABLE} setting; empty for other types
 * @param required     the instance cannot be saved without a value (its own or the default)
 * @param group        the group of fields in the form, e.g. «Оплаты»; null — the main group
 * @param options      the choices of a {@link Type#CHOICE} setting
 * @param optionsFrom  a {@link Type#CHOICE} setting whose choices come from the source: the name of a list the
 *                     plugin returns from {@code test} ({@link TestResult#options()}); null — {@link #options} only
 * @param columns      the columns of a {@link Type#TABLE} setting
 * @param visibleWhen  shown only when another setting has a value: {@code key=value}; null — always
 * @param pattern      a {@link Type#STRING} value must match it; null — any
 */
public record Setting(String key, String title, String description, Type type, String defaultValue,
                      List<Map<String, String>> defaultRows, boolean required, String group, List<Option> options,
                      String optionsFrom, List<Column> columns, String visibleWhen, String pattern) {

    private static final Pattern KEY = Pattern.compile("[a-z][a-zA-Z0-9.]*");

    public enum Type {
        /** One line */
        STRING,
        /** Several lines */
        TEXT,
        INTEGER,
        DECIMAL,
        BOOLEAN,
        /** One of {@link Setting#options()} or of the list named by {@link Setting#optionsFrom()} */
        CHOICE,
        /** A password or a token: stored encrypted, never shown, never exported */
        SECRET,
        /** An http(s) address */
        URL,
        /** A schedule, a cron expression of six fields: {@code 0 0 3 * * *} */
        CRON,
        /** Rows of {@link Setting#columns()}: a mapping «value of the source → value of visualms» and the like */
        TABLE
    }

    /** A choice: the value stored and what the administrator sees. */
    public record Option(String value, String title) {

        public Option {
            Objects.requireNonNull(value, "value");
            title = title == null ? value : title;
        }
    }

    /** A column of a {@link Type#TABLE} setting. */
    public record Column(String key, String title) {

        public Column {
            Objects.requireNonNull(key, "key");
            title = title == null ? key : title;
        }
    }

    public Setting {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(type, "type");
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("setting key «" + key + "» is not [a-z][a-zA-Z0-9.]*");
        }
        defaultRows = defaultRows == null ? List.of() : defaultRows.stream().map(Map::copyOf).toList();
        options = options == null ? List.of() : List.copyOf(options);
        columns = columns == null ? List.of() : List.copyOf(columns);
        if (type == Type.TABLE) {
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("table setting «" + key + "» has no columns");
            }
            if (defaultValue != null) {
                throw new IllegalArgumentException("table setting «" + key + "» takes defaultRows, not defaultValue");
            }
        } else if (!defaultRows.isEmpty() || !columns.isEmpty()) {
            throw new IllegalArgumentException("only a table setting has rows and columns: «" + key + "»");
        }
        if (type == Type.SECRET && defaultValue != null) {
            throw new IllegalArgumentException("a secret has no default: «" + key + "»");
        }
        if (type == Type.CHOICE && options.isEmpty() && optionsFrom == null) {
            throw new IllegalArgumentException("choice setting «" + key + "» has neither options nor optionsFrom");
        }
        if (visibleWhen != null && !visibleWhen.contains("=")) {
            throw new IllegalArgumentException("visibleWhen is key=value: «" + visibleWhen + "»");
        }
        if (pattern != null) {
            Pattern.compile(pattern);
        }
    }

    public static Setting of(String key, String title, Type type, String defaultValue) {
        return new Setting(key, title, null, type, defaultValue, null, false, null, null, null, null, null, null);
    }

    public static Setting string(String key, String title, String defaultValue) {
        return of(key, title, Type.STRING, defaultValue);
    }

    public static Setting url(String key, String title) {
        return of(key, title, Type.URL, null).mandatory();
    }

    public static Setting secret(String key, String title) {
        return of(key, title, Type.SECRET, null);
    }

    public static Setting bool(String key, String title, boolean defaultValue) {
        return of(key, title, Type.BOOLEAN, Boolean.toString(defaultValue));
    }

    public static Setting integer(String key, String title, Integer defaultValue) {
        return of(key, title, Type.INTEGER, defaultValue == null ? null : defaultValue.toString());
    }

    public static Setting choice(String key, String title, String defaultValue, Option... options) {
        return new Setting(key, title, null, Type.CHOICE, defaultValue, null, false, null, List.of(options), null,
                null, null, null);
    }

    /** A choice among a list read from the source by «Проверить» ({@link TestResult#options()}). */
    public static Setting choiceFrom(String key, String title, String list) {
        return new Setting(key, title, null, Type.CHOICE, null, null, false, null, null, list, null, null, null);
    }

    /** A table with the given columns and default rows (each row maps a column key to its value). */
    public static Setting table(String key, String title, List<Column> columns, List<Map<String, String>> rows) {
        return new Setting(key, title, null, Type.TABLE, null, rows, false, null, null, null, columns, null, null);
    }

    public Setting describedAs(String text) {
        return new Setting(key, title, text, type, defaultValue, defaultRows, required, group, options, optionsFrom,
                columns, visibleWhen, pattern);
    }

    public Setting mandatory() {
        return new Setting(key, title, description, type, defaultValue, defaultRows, true, group, options, optionsFrom,
                columns, visibleWhen, pattern);
    }

    public Setting inGroup(String name) {
        return new Setting(key, title, description, type, defaultValue, defaultRows, required, name, options,
                optionsFrom, columns, visibleWhen, pattern);
    }

    public Setting optionsFrom(String list) {
        return new Setting(key, title, description, type, defaultValue, defaultRows, required, group, options, list,
                columns, visibleWhen, pattern);
    }

    public Setting visibleWhen(String keyEqualsValue) {
        return new Setting(key, title, description, type, defaultValue, defaultRows, required, group, options,
                optionsFrom, columns, keyEqualsValue, pattern);
    }

    public Setting matching(String regex) {
        return new Setting(key, title, description, type, defaultValue, defaultRows, required, group, options,
                optionsFrom, columns, visibleWhen, regex);
    }
}
