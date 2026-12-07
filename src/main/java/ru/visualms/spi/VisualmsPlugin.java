package ru.visualms.spi;

import java.util.List;
import java.util.Set;

import ru.visualms.spi.intake.Preset;
import ru.visualms.spi.intake.RawRecord;
import ru.visualms.spi.intake.RunContext;
import ru.visualms.spi.intake.Setting;
import ru.visualms.spi.intake.Stream;
import ru.visualms.spi.intake.TargetUse;
import ru.visualms.spi.intake.TestContext;
import ru.visualms.spi.intake.TestResult;
import ru.visualms.spi.intake.TranslateContext;

/**
 * A visualms plugin: a jar in the {@code plugins} folder of the server that names its implementation in
 * {@code META-INF/services/ru.visualms.spi.VisualmsPlugin} and the SPI it was built against in its manifest
 * ({@link Spi#MANIFEST_ATTRIBUTE}). It is loaded once on start; a plugin that fails to load or needs another SPI
 * ({@link Spi#compatible(String)}) is skipped and listed in the admin panel with the reason.
 * <p>
 * A plugin sees only this SPI: it computes from {@link ReportData}, reads its sources through the core and submits
 * records to the core ({@link ru.visualms.spi.intake}); it never touches the database, the tables or the classes of
 * the core.
 * <p>
 * What a plugin does is declared by {@link #kinds()}; the core checks on loading that what is declared is there.
 */
public interface VisualmsPlugin {

    /** What a plugin does. Since 1.5; further kinds come with later versions. */
    enum Kind {
        /** Metrics, calculators, widget types, report templates — what plugins did before 1.5 */
        METRICS,
        /**
         * Reads a source itself, by the schedule of its {@link #streams() streams} or a button: {@link #fetch}, with
         * {@link #settings()} per instance
         */
        PULL,
        /** Turns raw records into records of the core's targets, {@link #translate}, declared by {@link #targets()} */
        TARGET
    }

    /** Unique, stable, lower case: {@code acme-retail}; prefixes the codes of its metrics ({@code acme-retail.foo}). */
    String id();

    String title();

    String version();

    /** Who made it, e.g. «ООО Акме»; the core's own plugins say «visualms». */
    String vendor();

    /** A plugin built before 1.5 does metrics only. Since 1.5 */
    default Set<Kind> kinds() {
        return Set.of(Kind.METRICS);
    }

    default List<MetricSource> metricSources() {
        return List.of();
    }

    default List<MetricCalculator> calculators() {
        return List.of();
    }

    default List<WidgetType> widgetTypes() {
        return List.of();
    }

    /**
     * Ready reports of the plugin's metrics: each is made once as a draft for the report editors (see
     * {@link ReportTemplate}). Since 1.3
     */
    default List<ReportTemplate> reportTemplates() {
        return List.of();
    }

    /** The settings of an instance, in the order of the form. Since 1.5 */
    default List<Setting> settings() {
        return List.of();
    }

    /** Ready sets of setting values for typical sources. Since 1.5 */
    default List<Preset> presets() {
        return List.of();
    }

    /** The plugin may be connected several times (two databases); false — one instance only. Since 1.5 */
    default boolean multipleInstances() {
        return true;
    }

    /** The streams {@link #fetch} reads (PULL). Since 1.5 */
    default List<Stream> streams() {
        return List.of();
    }

    /** The targets {@link #translate} submits to, with the mode proposed for each (TARGET). Since 1.5 */
    default List<TargetUse> targets() {
        return List.of();
    }

    /**
     * «Проверить»: reaches the source with the settings, stores nothing; fails with an
     * {@link ru.visualms.spi.intake.IntakeException}. Since 1.5
     */
    default TestResult test(TestContext ctx) {
        return TestResult.ok("Проверка не предусмотрена");
    }

    /** Reads one stream of the source for the run's period and puts raw records (PULL). Since 1.5 */
    default void fetch(RunContext ctx) {
        throw new UnsupportedOperationException("PULL is not implemented");
    }

    /**
     * Turns one raw record into records of targets (TARGET): none, one or several (a document with lines). Must not
     * depend on anything but the record and the settings: the core calls it again for a changed record, for a
     * preview and after the settings changed. Since 1.5
     */
    default void translate(RawRecord record, TranslateContext ctx) {
        throw new UnsupportedOperationException("TARGET is not implemented");
    }
}
