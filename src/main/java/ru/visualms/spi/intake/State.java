package ru.visualms.spi.intake;

/**
 * Short values the core keeps for an instance between runs: a cursor (the last version or date read), a token.
 * Written only when the run ends well; a failed run leaves the state as it was. The administrator can reset it. Since
 * 1.5
 */
public interface State {

    /** null — none. */
    String get(String key);

    /** null removes it. At most 4000 characters. */
    void put(String key, String value);
}
