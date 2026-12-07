package ru.visualms.spi.intake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import ru.visualms.spi.VisualmsPlugin;

class IntakeContractTest {

    @Test
    void settingsAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> Setting.string("Bad key", "x", null));
        assertThrows(IllegalArgumentException.class, () -> Setting.of("t", "x", Setting.Type.TABLE, null));
        assertThrows(IllegalArgumentException.class, () -> Setting.of("s", "x", Setting.Type.SECRET, "visible"));
        assertThrows(IllegalArgumentException.class, () -> Setting.of("c", "x", Setting.Type.CHOICE, "a"));
        assertThrows(IllegalArgumentException.class, () -> Setting.string("v", "x", null).visibleWhen("no-equals"));

        Setting org = Setting.choiceFrom("organization", "Организация", "organizations").inGroup("Источник");
        assertEquals("organizations", org.optionsFrom());
        Setting kinds = Setting.table("payments.kinds", "Виды операций",
                List.of(new Setting.Column("source", "В 1С"), new Setting.Column("kind", "Вид платежа")),
                List.of(Map.of("source", "ОплатаПокупателя", "kind", "RENT")));
        assertEquals(1, kinds.defaultRows().size());
        assertTrue(Setting.url("baseUrl", "Адрес").required());
    }

    @Test
    void settingsReadTypedValuesAndMappings() {
        Map<String, String> values = new HashMap<>();
        values.put("days", "45");
        values.put("share", "0,5");
        values.put("on", "true");
        Settings s = settings(values, Map.of("kinds", List.of(
                Map.of("source", "ОплатаПокупателя", "kind", "RENT"),
                Map.of("source", "", "kind", "SKIPPED"),
                Map.of("source", "ОплатаПокупателя", "kind", "SECOND"))));

        assertEquals(45, s.integer("days"));
        assertEquals(new BigDecimal("0.5"), s.decimal("share"));
        assertTrue(s.bool("on"));
        assertFalse(s.bool("missing"));
        assertEquals("x", s.string("missing", "x"));
        assertEquals(Map.of("ОплатаПокупателя", "RENT"), s.mapping("kinds", "source", "kind"),
                "blank keys skipped, the first row wins");
        IntakeException e = assertThrows(IntakeException.class, () -> s.require("missing"));
        assertEquals("не задана настройка «missing»", e.getMessage());
        values.put("days", "много");
        assertThrows(IntakeException.class, () -> s.integer("days"));
    }

    @Test
    void rawRecordReadsPathsAndOneCValues() {
        RawRecord r = new RawRecord("payments", "ref-1", LocalDate.of(2025, 3, 1), Map.of(
                "Date", "2025-03-01T00:00:00",
                "СуммаДокумента", new BigDecimal("150000.00"),
                "Контрагент", Map.of("ИНН", "7701234567", "Наименование", " "),
                "ДатаВходящегоДокумента", "0001-01-01T00:00:00",
                "Posted", true,
                "SapDate", "/Date(1740787200000)/",
                "Сумма", "1 234,50",
                "РасшифровкаПлатежа", List.of(Map.of("Сумма", new BigDecimal("100")), "not a row")));

        assertEquals(LocalDate.of(2025, 3, 1), r.date("Date"));
        assertEquals(LocalDate.of(2025, 3, 1), r.date("SapDate"));
        assertNull(r.date("ДатаВходящегоДокумента"), "1С's empty date");
        assertEquals("7701234567", r.string("Контрагент.ИНН"));
        assertNull(r.string("Контрагент.Наименование"), "blank is null");
        assertNull(r.string("Контрагент.КПП.Нет"));
        assertEquals(new BigDecimal("150000.00"), r.decimal("СуммаДокумента"));
        assertEquals(new BigDecimal("1234.50"), r.decimal("Сумма"));
        assertTrue(r.bool("Posted"));
        assertEquals(1, r.rows("РасшифровкаПлатежа").size());
        assertEquals(new BigDecimal("100"),
                RawRecord.of(r, r.rows("РасшифровкаПлатежа").get(0)).decimal("Сумма"));
        assertEquals(LocalDate.of(2025, 3, 1), RawRecord.parseDate("01.03.2025"));
        assertThrows(IntakeException.class, () -> new RawRecord("s", "k", null, Map.of("d", "вчера")).date("d"));
    }

    @Test
    void submissionTakesPlainValuesOnly() {
        Submission s = Submission.of("accrual", "act:1:1")
                .field("amount", new BigDecimal("100.00"))
                .field("months", 3)
                .field("date", LocalDate.of(2025, 3, 31))
                .field("note", null)
                .ref("lease", "contract:7", Submission.Match.of("number+date",
                        Map.of("number", "А-15", "date", LocalDate.of(2025, 1, 1))))
                .refAs("landlord", "lessor", null, Submission.Match.of("inn", Map.of("inn", "7701234567")))
                .build();

        assertEquals(3L, s.fields().get("months"), "integers are Long");
        assertTrue(s.fields().containsKey("note"));
        assertEquals(List.of("lease", "landlord"), s.refs().stream().map(Submission.Ref::field).toList());
        assertEquals("lessor", s.refs().get(1).target());

        IllegalArgumentException money = assertThrows(IllegalArgumentException.class,
                () -> Submission.of("accrual", "k").field("amount", 100.5).build());
        assertTrue(money.getMessage().contains("never floating point"));
        assertThrows(IllegalArgumentException.class, () -> Submission.of("accrual", " ").build());
        assertThrows(IllegalArgumentException.class, () -> Submission.of("accrual", "k").ref("lease", null));
        assertThrows(IllegalArgumentException.class, () -> Submission.Match.of("inn", Map.of("inn", new Object())));
    }

    @Test
    void streamsAndPeriods() {
        assertThrows(IllegalArgumentException.class, () -> Stream.of("Payments", "Оплаты", null, 45));
        assertThrows(IllegalArgumentException.class, () -> Stream.of("payments", "Оплаты", null, -1));
        assertTrue(Stream.of("payments", "Оплаты", "0 0 * * * *", 45).keepRaw());

        Period p = new Period(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 31));
        assertTrue(p.contains(LocalDate.of(2025, 1, 31)));
        assertFalse(p.contains(LocalDate.of(2025, 2, 1)));
        assertFalse(Period.NONE.dated());
        assertThrows(IllegalArgumentException.class, () -> new Period(LocalDate.of(2025, 1, 1), null));
        assertThrows(IllegalArgumentException.class,
                () -> new Period(LocalDate.of(2025, 2, 1), LocalDate.of(2025, 1, 1)));
    }

    @Test
    void aPluginOfOlderSpiDoesMetricsOnly() {
        VisualmsPlugin old = new VisualmsPlugin() {
            public String id() {
                return "old";
            }

            public String title() {
                return "Old";
            }

            public String version() {
                return "1";
            }

            public String vendor() {
                return "visualms";
            }
        };
        assertEquals(Set.of(VisualmsPlugin.Kind.METRICS), old.kinds());
        assertTrue(old.settings().isEmpty() && old.streams().isEmpty() && old.targets().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> old.fetch(null));
        assertEquals(Mode.WEB_SCOPE, TargetUse.of("accrual").preferred(), "approval by default");
        assertEquals(Mode.WEB_SCOPE, new TargetUse("accrual", null).preferred());
    }

    private static Settings settings(Map<String, String> values, Map<String, List<Map<String, String>>> tables) {
        return new Settings() {
            public String string(String key) {
                String v = values.get(key);
                return v == null || v.isBlank() ? null : v;
            }

            public List<Map<String, String>> table(String key) {
                return tables.getOrDefault(key, List.of());
            }
        };
    }
}
