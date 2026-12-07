package ru.visualms.examples.intake;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import ru.visualms.spi.intake.IntakeException;
import ru.visualms.spi.intake.RawRecord;
import ru.visualms.spi.intake.Settings;
import ru.visualms.spi.intake.Submission;
import ru.visualms.spi.intake.Submission.Match;
import ru.visualms.spi.intake.TranslateContext;

/**
 * Turns a payment into a {@code payment} and each line of an act into an {@code accrual}, both referring to the
 * lease by the plugin's key of the contract and, failing that, by the conditions in the order the settings choose.
 * Contracts and telemetry give no records: contracts are only what the references point to.
 */
final class Translator {

    private final TranslateContext ctx;
    private final Settings s;

    Translator(TranslateContext ctx) {
        this.ctx = ctx;
        this.s = ctx.settings();
    }

    void translate(RawRecord r) {
        if ("translate".equals(s.string("fail.on")) && r.key().hashCode() % 20 == 0) {
            throw new IntakeException("Не удалось перевести запись (имитация: «Сломаться на шаге» = «Перевод»)");
        }
        if (Boolean.TRUE.equals(r.bool("DeletionMark"))) {
            return;
        }
        if (s.bool("posted.only") && Boolean.FALSE.equals(r.bool("Posted"))) {
            return;
        }
        switch (r.stream()) {
            case IntakeDemoPlugin.PAYMENTS -> payment(r);
            case IntakeDemoPlugin.ACTS -> accruals(r);
            default -> {
                // a dictionary or telemetry: nothing to submit
            }
        }
    }

    private void payment(RawRecord r) {
        String operation = r.string("ВидОперации");
        Map<String, String> kinds = s.mapping("payments.kinds", "operation", "kind");
        String kind = kinds.get(operation);
        if (kind == null) {
            ctx.log().warn(r.key(), "Вид операции «" + operation + "» не сопоставлен — оплата пропущена");
            return;
        }
        Submission.Builder b = Submission.of("payment", "payment:" + r.key())
                .field("date", r.date("Date"))
                .field("number", r.string("Number"))
                .field("amount", r.decimal("СуммаДокумента"))
                .field("purpose", r.string("НазначениеПлатежа"))
                .field("kind", kind);
        lease(b, r);
        lessee(b, r);
        spoil(b, r);
        ctx.submit(b);
    }

    private void accruals(RawRecord r) {
        LocalDate date = r.date("Date");
        boolean vatIncluded = s.bool("accrual.vatIncluded");
        List<Map<String, Object>> lines = r.rows("Услуги");
        if (lines.isEmpty()) {
            ctx.log().warn(r.key(), "В акте нет строк");
        }
        for (Map<String, Object> l : lines) {
            RawRecord line = RawRecord.of(r, l);
            BigDecimal sum = line.decimal("Сумма");
            BigDecimal vat = line.decimal("СуммаНДС");
            Submission.Builder b = Submission.of("accrual", "accrual:" + r.key() + ":" + line.string("НомерСтроки"))
                    .field("date", date)
                    .field("month", date == null ? null : date.withDayOfMonth(1))
                    .field("number", r.string("Number"))
                    .field("kind", line.string("Номенклатура"))
                    .field("amount", vatIncluded || sum == null || vat == null ? sum : sum.add(vat))
                    .field("vat", vat);
            lease(b, r);
            spoil(b, line);
            ctx.submit(b);
        }
    }

    private void lease(Submission.Builder b, RawRecord r) {
        String number = r.string("Договор.Номер");
        LocalDate date = r.date("Договор.Дата");
        String inn = r.string("Контрагент.ИНН");
        Match byNumber = Match.of("number+date", Map.of("number", nz(number), "date", date == null ? "" : date));
        Match byInn = Match.of("lesseeInn+number", Map.of("inn", nz(inn), "number", nz(number)));
        Match single = Match.of("singleActiveByLesseeInn", Map.of("inn", nz(inn)));
        String key = r.string("Договор.Ref_Key") == null ? null : "contract:" + r.string("Договор.Ref_Key");
        if ("inn".equals(s.string("match.order"))) {
            b.ref("lease", key, byInn, byNumber, single);
        } else {
            b.ref("lease", key, byNumber, byInn, single);
        }
    }

    private void lessee(Submission.Builder b, RawRecord r) {
        String inn = r.string("Контрагент.ИНН");
        String kpp = r.string("Контрагент.КПП");
        if (inn != null) {
            b.ref("lessee", "lessee:" + inn + "/" + (kpp == null ? "" : kpp),
                    Match.of("inn+kpp", Map.of("inn", inn, "kpp", nz(kpp))), Match.of("inn", Map.of("inn", inn)));
        }
    }

    /** «Доля испорченных записей»: an unknown field the core warns about. */
    private void spoil(Submission.Builder b, RawRecord r) {
        BigDecimal share = s.decimal("bad.share");
        if (share != null && share.signum() > 0 && Math.floorMod(r.key().hashCode(), 100) < share.doubleValue() * 100) {
            b.field("unknownField", "испорчено нарочно");
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
