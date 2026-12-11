package ru.visualms.examples.intake;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ru.visualms.spi.intake.IntakeException;
import ru.visualms.spi.intake.Period;
import ru.visualms.spi.intake.RunContext;
import ru.visualms.spi.intake.Settings;

/**
 * Makes up 1C-like documents from the seed. A document is the same in every run except for the run's
 * «generation» (kept in the state): a share of documents changes its sum and a few disappear in each generation.
 */
final class Generator {

    private static final String[] OPERATIONS = {"ОплатаПокупателя", "ОплатаПокупателя", "ОплатаПокупателя",
            "ПоступлениеОбеспечения", "ПрочееПоступление", "ВозвратОтПоставщика"};
    private static final String[] SERVICES = {"Аренда", "Коммунальные услуги", "Эксплуатационные расходы"};

    private final RunContext ctx;
    private final Settings s;
    private final long seed;
    private final int generation;
    private final double changeShare;
    private final double disappearShare;
    private final int slowMs;

    Generator(RunContext ctx) {
        this.ctx = ctx;
        this.s = ctx.settings();
        this.seed = s.integer("seed") == null ? 42 : s.integer("seed");
        String key = "generation." + ctx.stream();
        String g = ctx.state().get(key);
        this.generation = g == null ? 1 : Integer.parseInt(g) + 1;
        ctx.state().put(key, Integer.toString(generation));
        this.changeShare = share("changeShare");
        this.disappearShare = share("disappearShare");
        this.slowMs = s.integer("slow.ms") == null ? 0 : s.integer("slow.ms");
    }

    void read() {
        ctx.log().info("Поток «" + ctx.stream() + "», поколение " + generation + ", период "
                + (ctx.period().dated() ? ctx.period().from() + " — " + ctx.period().to() : "без дат")
                + (ctx.full() ? ", перечитать всё" : ""));
        int put = switch (ctx.stream()) {
            case IntakeDemoPlugin.CONTRACTS -> contracts();
            case IntakeDemoPlugin.PAYMENTS -> payments();
            case IntakeDemoPlugin.ACTS -> acts();
            case IntakeDemoPlugin.TELEMETRY -> telemetry();
            default -> throw new IntakeException("Неизвестный поток «" + ctx.stream() + "»");
        };
        if (ctx.cancelled()) {
            ctx.log().warn("Прогон отменён, прочитано " + put);
            return;
        }
        ctx.records().complete(ctx.stream(), ctx.period());
        ctx.log().info("Записей: " + put);
    }

    private int contracts() {
        int n = 0;
        for (int j = 1; j <= contractCount(); j++) {
            if (!put(IntakeDemoPlugin.CONTRACTS, "C-" + j, null, contract(j), n)) {
                break;
            }
            n++;
        }
        return n;
    }

    private int payments() {
        Period p = dated();
        int perDay = Math.max(0, s.integer("documents.perDay") == null ? 3 : s.integer("documents.perDay"));
        int total = (int) (p.to().toEpochDay() - p.from().toEpochDay() + 1) * perDay;
        int n = 0;
        for (LocalDate d = p.from(); !d.isAfter(p.to()); d = d.plusDays(1)) {
            for (int k = 0; k < perDay; k++) {
                String key = "PAY-" + d + "-" + k;
                if (gone(key)) {
                    continue;
                }
                if ("fetch".equals(s.string("fail.on")) && n >= total / 2) {
                    throw new IntakeException("Источник оборвал соединение (имитация: «Сломаться на шаге» = «Чтение»)");
                }
                int j = 1 + (int) (unit(key, 1) * contractCount());
                Map<String, Object> c = contract(j);
                Map<String, Object> doc = new LinkedHashMap<>();
                doc.put("Ref_Key", key);
                doc.put("Number", prefix() + "П" + d.toString().replace("-", "") + k);
                doc.put("Date", d + "T00:00:00");
                doc.put("Posted", unit(key, 2) > 0.05);
                doc.put("DeletionMark", unit(key, 3) < 0.02);
                doc.put("ВидОперации", OPERATIONS[(int) (unit(key, 4) * OPERATIONS.length)]);
                doc.put("СуммаДокумента", amount(key, 50_000, 400_000));
                doc.put("Контрагент", c.get("Контрагент"));
                doc.put("Договор", Map.of("Ref_Key", c.get("Ref_Key"), "Номер", c.get("Номер"), "Дата", c.get("Дата")));
                doc.put("НазначениеПлатежа", s.string("payments.purpose", "")
                        .replace("{contract}", String.valueOf(c.get("Номер")))
                        .replace("{month}", YearMonth.from(d).toString()));
                if (!put(IntakeDemoPlugin.PAYMENTS, key, d, doc, n)) {
                    return n;
                }
                n++;
            }
        }
        return n;
    }

    private int acts() {
        Period p = dated();
        int n = 0;
        for (YearMonth m = YearMonth.from(p.from()); !m.isAfter(YearMonth.from(p.to())); m = m.plusMonths(1)) {
            LocalDate day = m.atEndOfMonth();
            if (!p.contains(day)) {
                continue;
            }
            for (int j = 1; j <= contractCount(); j++) {
                String key = "ACT-" + m + "-" + j;
                if (gone(key)) {
                    continue;
                }
                Map<String, Object> c = contract(j);
                List<Map<String, Object>> lines = new ArrayList<>();
                for (int i = 0; i < SERVICES.length; i++) {
                    if (i > 0 && unit(key, 10 + i) < 0.4) {
                        continue;
                    }
                    BigDecimal sum = amount(key + ":" + i, i == 0 ? 80_000 : 5_000, i == 0 ? 300_000 : 40_000);
                    lines.add(Map.of("НомерСтроки", i + 1, "Номенклатура", SERVICES[i], "Сумма", sum,
                            "СуммаНДС", sum.multiply(new BigDecimal("20")).divide(new BigDecimal("120"), 2,
                                    RoundingMode.HALF_UP)));
                }
                Map<String, Object> doc = new LinkedHashMap<>();
                doc.put("Ref_Key", key);
                doc.put("Number", prefix() + "А" + m.toString().replace("-", "") + "-" + j);
                doc.put("Date", day + "T23:59:59");
                doc.put("Posted", unit(key, 2) > 0.03);
                doc.put("DeletionMark", false);
                doc.put("Контрагент", c.get("Контрагент"));
                doc.put("Договор", Map.of("Ref_Key", c.get("Ref_Key"), "Номер", c.get("Номер"), "Дата", c.get("Дата")));
                doc.put("Услуги", lines);
                if (!put(IntakeDemoPlugin.ACTS, key, day, doc, n)) {
                    return n;
                }
                n++;
            }
        }
        return n;
    }

    private int telemetry() {
        Period p = dated();
        int n = 0;
        for (LocalDate d = p.from(); !d.isAfter(p.to()); d = d.plusDays(1)) {
            for (int meter = 1; meter <= 3; meter++) {
                String key = "TM-" + d + "-" + meter;
                Map<String, Object> doc = Map.of("Счётчик", "M-" + meter, "День", d.toString(),
                        "Показание", amount(key, 100, 900));
                if (!put(IntakeDemoPlugin.TELEMETRY, key, d, doc, n)) {
                    return n;
                }
                n++;
            }
        }
        return n;
    }

    /** Puts a record; false — the run was cancelled. */
    private boolean put(String stream, String key, LocalDate day, Map<String, Object> doc, int n) {
        if (ctx.cancelled()) {
            return false;
        }
        if (slowMs > 0) {
            try {
                Thread.sleep(slowMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        ctx.records().put(stream, key, day, doc);
        return true;
    }

    private Map<String, Object> contract(int j) {
        String key = "C-" + j;
        String inn = String.format("77%08d", Math.abs(mix(seed * 7919 + j)) % 100_000_000L);
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("Ref_Key", key);
        c.put("Номер", prefix() + "Д-" + j + "/2025");
        c.put("Дата", LocalDate.of(2025, 1, 1).plusDays(j * 3L) + "T00:00:00");
        c.put("Контрагент", Map.of("ИНН", inn, "КПП", "770101001", "Наименование", "ООО «Арендатор " + j + "»"));
        c.put("ВидДоговора", "СПокупателем");
        return c;
    }

    private Period dated() {
        if (!ctx.period().dated()) {
            throw new IntakeException("Для потока «" + ctx.stream() + "» нужен период");
        }
        return ctx.period();
    }

    private int contractCount() {
        Integer n = s.integer("contracts.count");
        return Math.max(1, n == null ? 12 : n);
    }

    private String prefix() {
        return s.string("number.prefix", "");
    }

    /** The document is gone from the source in this generation. */
    private boolean gone(String key) {
        return generation > 1 && unit(key + "#gone" + generation, 0) < disappearShare;
    }

    /** A sum between the bounds, changed in this generation for a share of the documents. */
    private BigDecimal amount(String key, long min, long max) {
        long base = min + (long) (unit(key, 5) * (max - min));
        if (unit(key + "#change" + generation, 0) < changeShare) {
            base += 1_000L * generation;
        }
        return BigDecimal.valueOf(base * 100 + (long) (unit(key, 6) * 100), 2);
    }

    private double share(String setting) {
        BigDecimal v = s.decimal(setting);
        if (v == null) {
            return 0;
        }
        if (v.signum() < 0 || v.compareTo(BigDecimal.ONE) > 0) {
            throw new IntakeException("«" + setting + "» должна быть от 0 до 1");
        }
        return v.doubleValue();
    }

    /** A number in [0, 1) fixed by the seed, the key and the salt. */
    double unit(String key, int salt) {
        return (mix(seed * 1_000_003L + key.hashCode() * 31L + salt) >>> 11) * 0x1.0p-53;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }
}
