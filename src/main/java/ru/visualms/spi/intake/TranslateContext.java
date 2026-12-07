package ru.visualms.spi.intake;

/**
 * What {@code translate} gets for one raw record. Everything submitted is attributed to that record: when the record
 * changes, the core translates it again, and a submission the new translation no longer makes is proposed to undo;
 * when it is gone from the source, so are its submissions. The same translation runs for «Предпросмотр» — then
 * nothing is stored, only counted — and for «Перевести заново» after the settings changed. Since 1.5
 */
public interface TranslateContext {

    Settings settings();

    /** The description of a target; fails for a target the core does not have. */
    TargetInfo target(String code);

    /**
     * A record of a target. An unknown field or condition, a missing required field or a value of the wrong type is a
     * warning about this raw record, not a failure of the run.
     */
    void submit(Submission submission);

    default void submit(Submission.Builder submission) {
        submit(submission.build());
    }

    RunLog log();
}
