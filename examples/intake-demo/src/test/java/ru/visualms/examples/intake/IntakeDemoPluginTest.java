package ru.visualms.examples.intake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import ru.visualms.spi.VisualmsPlugin;
import ru.visualms.spi.intake.IntakeException;
import ru.visualms.spi.intake.Period;
import ru.visualms.spi.intake.RawRecord;
import ru.visualms.spi.intake.RawRecords;
import ru.visualms.spi.intake.ReadHttp;
import ru.visualms.spi.intake.RunContext;
import ru.visualms.spi.intake.RunLog;
import ru.visualms.spi.intake.Setting;
import ru.visualms.spi.intake.Settings;
import ru.visualms.spi.intake.State;
import ru.visualms.spi.intake.Submission;
import ru.visualms.spi.intake.TargetInfo;
import ru.visualms.spi.intake.TestContext;
import ru.visualms.spi.intake.TranslateContext;

/** Runs the plugin the way the core does: defaults of its settings, an in-memory store, a recording translation. */
class IntakeDemoPluginTest {

    private final IntakeDemoPlugin plugin = new IntakeDemoPlugin();
    private final Map<String, String> values = new HashMap<>();
    private final Map<String, String> state = new HashMap<>();
    private final Map<String, RawRecord> store = new LinkedHashMap<>();
    private final List<String> completed = new ArrayList<>();
    private final List<Submission> submitted = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Period january = new Period(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

    @Test
    void declaresEveryKindOfSettingWithValidPresets() {
        assertEquals(Set.of(VisualmsPlugin.Kind.PULL, VisualmsPlugin.Kind.TARGET), plugin.kinds());
        Set<Setting.Type> types = new HashSet<>();
        Set<String> keys = new HashSet<>();
        for (Setting s : plugin.settings()) {
            types.add(s.type());
            assertTrue(keys.add(s.key()), "unique key " + s.key());
        }
        assertEquals(Set.of(Setting.Type.values()), types, "a setting of every type");
        plugin.presets().forEach(p -> {
            assertTrue(keys.containsAll(p.values().keySet()), "preset " + p.code() + " names declared settings");
            assertTrue(keys.containsAll(p.tables().keySet()));
        });
        assertEquals(List.of("payments", "acts", "contracts", "telemetry"),
                plugin.streams().stream().map(ru.visualms.spi.intake.Stream::code).toList());
    }

    @Test
    void generatesTheSameDocumentsForTheSameSeedAndTranslatesThem() {
        fetch("payments", january);
        fetch("acts", january);
        assertEquals(93, store.values().stream().filter(r -> r.stream().equals("payments")).count(), "31 days × 3");
        assertEquals(12, store.values().stream().filter(r -> r.stream().equals("acts")).count(), "one act per contract");
        assertEquals(List.of("payments 2026-01-01..2026-01-31", "acts 2026-01-01..2026-01-31"), completed);

        store.values().forEach(this::translate);
        assertTrue(submitted.stream().anyMatch(s -> s.target().equals("payment")));
        Submission accrual = submitted.stream().filter(s -> s.target().equals("accrual")).findFirst().orElseThrow();
        assertEquals(LocalDate.of(2026, 1, 1), accrual.fields().get("month"));
        assertEquals("lease", accrual.refs().get(0).target());
        assertEquals("number+date", accrual.refs().get(0).fallback().get(0).condition());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("ВозвратОтПоставщика")), "an unmapped operation");
    }

    @Test
    void aNewGenerationChangesAndDropsSomeDocuments() {
        values.put("changeShare", "0.5");
        values.put("disappearShare", "0.2");
        fetch("payments", january);
        Map<String, Object> first = new HashMap<>();
        store.forEach((k, v) -> first.put(k, v.payload()));
        store.clear();
        fetch("payments", january);

        assertTrue(store.size() < first.size(), "some are gone");
        assertTrue(store.keySet().stream().anyMatch(k -> !first.get(k).equals(store.get(k).payload())), "some changed");
        assertEquals("2", state.get("generation.payments"));
    }

    @Test
    void theDebuggingSettingsFailOnPurpose() {
        values.put("fail.on", "test");
        assertThrows(IntakeException.class, () -> plugin.test(testContext()));
        values.put("fail.on", "fetch");
        assertThrows(IntakeException.class, () -> fetch("payments", january));
        values.put("fail.on", "none");
        values.put("bad.share", "1");
        store.clear();
        fetch("payments", january);
        store.values().forEach(this::translate);
        assertTrue(submitted.stream().allMatch(s -> s.fields().containsKey("unknownField")));
    }

    @Test
    void testOffersTheOrganizations() {
        var r = plugin.test(testContext());
        assertFalse(r.options().get("organizations").isEmpty());
        assertNotEquals(null, r.message());
    }

    private void fetch(String stream, Period period) {
        plugin.fetch(new RunContext() {
            public Settings settings() {
                return settings0();
            }

            public String stream() {
                return stream;
            }

            public Period period() {
                return period;
            }

            public boolean full() {
                return false;
            }

            public State state() {
                return new State() {
                    public String get(String key) {
                        return state.get(key);
                    }

                    public void put(String key, String value) {
                        state.put(key, value);
                    }
                };
            }

            public RawRecords records() {
                return new RawRecords() {
                    public void put(String stream, String key, LocalDate day, Map<String, Object> payload) {
                        store.put(key, new RawRecord(stream, key, day, payload));
                    }

                    public void complete(String stream, Period p) {
                        completed.add(stream + " " + p.from() + ".." + p.to());
                    }
                };
            }

            public ReadHttp http() {
                return new ReadHttp() {
                    public Object json(Request request) {
                        throw new UnsupportedOperationException();
                    }

                    public String text(Request request) {
                        throw new UnsupportedOperationException();
                    }

                    public void odata(Request request, Consumer<List<Map<String, Object>>> page) {
                        throw new UnsupportedOperationException();
                    }
                };
            }

            public RunLog log() {
                return log0();
            }

            public boolean cancelled() {
                return false;
            }
        });
    }

    private void translate(RawRecord r) {
        plugin.translate(r, new TranslateContext() {
            public Settings settings() {
                return settings0();
            }

            public TargetInfo target(String code) {
                throw new UnsupportedOperationException();
            }

            public void submit(Submission s) {
                submitted.add(s);
            }

            public RunLog log() {
                return log0();
            }
        });
    }

    private TestContext testContext() {
        return new TestContext() {
            public Settings settings() {
                return settings0();
            }

            public ReadHttp http() {
                return null;
            }

            public RunLog log() {
                return log0();
            }
        };
    }

    /** The plugin's defaults under the test's values, as the core resolves them. */
    private Settings settings0() {
        return new Settings() {
            public String string(String key) {
                String v = values.get(key);
                if (v == null) {
                    v = plugin.settings().stream().filter(s -> s.key().equals(key)).map(Setting::defaultValue)
                            .findFirst().orElse(null);
                }
                return v == null || v.isBlank() ? null : v;
            }

            public List<Map<String, String>> table(String key) {
                return plugin.settings().stream().filter(s -> s.key().equals(key)).map(Setting::defaultRows)
                        .findFirst().orElse(List.of());
            }
        };
    }

    private RunLog log0() {
        return new RunLog() {
            public void info(String message) {
            }

            public void warn(String message) {
                warnings.add(message);
            }

            public void warn(String recordKey, String message) {
                warnings.add(recordKey + ": " + message);
            }
        };
    }
}
