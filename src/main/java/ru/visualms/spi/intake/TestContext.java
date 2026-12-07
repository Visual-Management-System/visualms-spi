package ru.visualms.spi.intake;

/** What «Проверить» gets: the settings and the reader, nothing is stored. Since 1.5 */
public interface TestContext {

    Settings settings();

    ReadHttp http();

    RunLog log();
}
