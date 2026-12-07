package ru.visualms.spi.intake;

/**
 * What a run of {@code fetch} gets from the core. A run is one stream of one instance; the core never runs the same
 * instance twice at a time, whatever the number of its servers. Since 1.5
 */
public interface RunContext {

    Settings settings();

    /** The {@link Stream#code()} being read. */
    String stream();

    /** The days to read: by the stream's {@link Stream#periodDays()} or as the administrator chose for this run. */
    Period period();

    /** «Перечитать всё»: ignore the cursor in {@link #state()} and read the whole period. */
    boolean full();

    State state();

    RawRecords records();

    ReadHttp http();

    RunLog log();

    /** The administrator cancelled the run: stop reading; what was put stays, {@code complete} must not be called. */
    boolean cancelled();
}
