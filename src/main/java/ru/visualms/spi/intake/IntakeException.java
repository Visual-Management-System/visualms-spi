package ru.visualms.spi.intake;

/**
 * The plugin could not do its work: the source is unreachable, a setting is wrong, the data is not what was expected.
 * The message is shown to the administrator as is, so write it for them, in Russian. Since 1.5
 */
public class IntakeException extends RuntimeException {

    public IntakeException(String message) {
        super(message);
    }

    public IntakeException(String message, Throwable cause) {
        super(message, cause);
    }
}
