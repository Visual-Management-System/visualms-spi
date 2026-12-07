package ru.visualms.spi.intake;

/**
 * How the records of a target reach the core. The plugin proposes a mode ({@link TargetUse}); the client's
 * administrator decides, and a new instance always starts with {@link #WEB_SCOPE}. Since 1.5
 */
public enum Mode {
    /** Every change waits for a person on the page of its entity (accruals, payments, leases…) */
    WEB_SCOPE,
    /**
     * Applied by the client's auto-approval rule; what does not match exactly, fails a check, conflicts with a manual
     * edit or is an outlier still waits for a person
     */
    WEB_SPEC
}
