package ru.visualms.spi.intake;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A ready set of setting values for a typical source, e.g. «1С:Бухгалтерия 3.0» or «1С:УТ 11». The administrator
 * chooses a preset and changes only what differs; a value of the preset wins over the setting's default and loses to
 * the instance's own. Since 1.5
 *
 * @param code   stable within the plugin, stored with the instance
 * @param values scalar values by setting key
 * @param tables rows of table settings by setting key
 */
public record Preset(String code, String title, String description, Map<String, String> values,
                     Map<String, List<Map<String, String>>> tables) {

    public Preset {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(title, "title");
        values = values == null ? Map.of() : Map.copyOf(values);
        tables = tables == null ? Map.of() : Map.copyOf(tables);
    }

    public static Preset of(String code, String title, Map<String, String> values) {
        return new Preset(code, title, null, values, null);
    }
}
