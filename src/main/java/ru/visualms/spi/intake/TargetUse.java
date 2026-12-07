package ru.visualms.spi.intake;

import java.util.Objects;

/**
 * A target the plugin fills ({@code accrual}, {@code payment}, {@code lease}…, see {@link TargetInfo}) and the mode
 * it proposes. A plugin submitting to a target it did not declare is an error of the run. Since 1.5
 */
public record TargetUse(String target, Mode preferred) {

    public TargetUse {
        Objects.requireNonNull(target, "target");
        preferred = preferred == null ? Mode.WEB_SCOPE : preferred;
    }

    public static TargetUse of(String target) {
        return new TargetUse(target, Mode.WEB_SCOPE);
    }
}
