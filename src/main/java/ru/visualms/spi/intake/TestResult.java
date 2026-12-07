package ru.visualms.spi.intake;

import java.util.List;
import java.util.Map;

/**
 * The result of «Проверить»: what was found, for the administrator, and the lists of choices read from the source
 * for the settings that name them ({@link Setting#optionsFrom()}): organizations, catalogs, cash registers. A check
 * that fails throws an {@link IntakeException}. Since 1.5
 */
public record TestResult(String message, Map<String, List<Setting.Option>> options) {

    public TestResult {
        options = options == null ? Map.of() : Map.copyOf(options);
    }

    public static TestResult ok(String message) {
        return new TestResult(message, null);
    }
}
