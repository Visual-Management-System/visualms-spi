package ru.visualms.spi.intake;

import java.time.LocalDate;
import java.util.Map;

/**
 * The core's store of raw records: one current version per stream and key. A record whose content did not change is
 * not stored again; a changed one becomes a new version and is translated again. Since 1.5
 */
public interface RawRecords {

    /**
     * Puts a record as the source returned it.
     *
     * @param stream  one of the plugin's {@link Stream streams}
     * @param key     stable in the source between runs, at most 256 characters: {@code Ref_Key}, «ИНН/КПП»…
     * @param day     the record's date (a document's date) for a dated stream; null for a dictionary
     * @param payload maps, lists, {@code String}, {@code Number}, {@code Boolean} and null — nothing else
     */
    void put(String stream, String key, LocalDate day, Map<String, Object> payload);

    default void put(String stream, String key, Map<String, Object> payload) {
        put(stream, key, null, payload);
    }

    /**
     * Says the stream was read in full for the period ({@link Period#NONE} — the whole stream): a record of the
     * period the run did not put is gone from the source, and the core proposes to undo what was made of it. Without
     * this call nothing is considered gone — call it only after a complete, successful read.
     */
    void complete(String stream, Period period);
}
