package ru.visualms.spi.intake;

/**
 * Lines of the run's journal, shown to the administrator. A warning about one record names its key so the record can
 * be found among the raw data. Since 1.5
 */
public interface RunLog {

    void info(String message);

    void warn(String message);

    /** A problem with one record that does not stop the run. */
    void warn(String recordKey, String message);
}
