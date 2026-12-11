package ru.visualms.examples.intake;

import java.util.List;
import java.util.Map;
import java.util.Set;

import ru.visualms.spi.VisualmsPlugin;
import ru.visualms.spi.intake.IntakeException;
import ru.visualms.spi.intake.Mode;
import ru.visualms.spi.intake.Preset;
import ru.visualms.spi.intake.RawRecord;
import ru.visualms.spi.intake.ReadHttp;
import ru.visualms.spi.intake.RunContext;
import ru.visualms.spi.intake.Setting;
import ru.visualms.spi.intake.Setting.Column;
import ru.visualms.spi.intake.Setting.Option;
import ru.visualms.spi.intake.Setting.Type;
import ru.visualms.spi.intake.Settings;
import ru.visualms.spi.intake.Stream;
import ru.visualms.spi.intake.TargetUse;
import ru.visualms.spi.intake.TestContext;
import ru.visualms.spi.intake.TestResult;
import ru.visualms.spi.intake.TranslateContext;

/**
 * A test plugin of data intake: it declares a setting of every type, presets, four streams (dated, a dictionary, a
 * high-volume one without raw records) and two targets, and makes up 1C-like documents from a seed, so an instance
 * can be tried without any outside system. Each run changes a share of the documents and drops a few, so the core's
 * «new / changed / gone» can be seen. The «Отладка» (debugging) settings make it fail, slow down or submit bad
 * records on purpose. The «http» source reads a real 1C OData service instead.
 */
public class IntakeDemoPlugin implements VisualmsPlugin {

    static final String PAYMENTS = "payments";
    static final String ACTS = "acts";
    static final String CONTRACTS = "contracts";
    static final String TELEMETRY = "telemetry";

    @Override
    public String id() {
        return "intake-demo";
    }

    @Override
    public String title() {
        return "Тестовый источник данных";
    }

    @Override
    public String version() {
        return "0.1.0";
    }

    @Override
    public String vendor() {
        return "visualms";
    }

    @Override
    public Set<Kind> kinds() {
        return Set.of(Kind.PULL, Kind.TARGET);
    }

    @Override
    public List<Setting> settings() {
        String source = "Источник";
        String data = "Данные";
        String translation = "Перевод";
        String debug = "Отладка";
        return List.of(
                Setting.choice("source.mode", "Откуда брать данные", "generated",
                                new Option("generated", "Сгенерировать"), new Option("http", "1С по OData"))
                        .describedAs("«Сгенерировать» не требует внешней системы").mandatory().inGroup(source),
                Setting.of("baseUrl", "Адрес OData", Type.URL, null)
                        .describedAs("http://сервер/база/odata/standard.odata").inGroup(source)
                        .visibleWhen("source.mode=http"),
                Setting.string("username", "Логин", null).inGroup(source).visibleWhen("source.mode=http"),
                Setting.secret("password", "Пароль").inGroup(source).visibleWhen("source.mode=http"),
                Setting.choiceFrom("organization", "Организация", "organizations")
                        .describedAs("Список появляется после «Проверить»").inGroup(source),

                Setting.integer("seed", "Зерно генератора", 42).describedAs("Одно зерно — одни и те же данные")
                        .mandatory().inGroup(data).visibleWhen("source.mode=generated"),
                Setting.integer("documents.perDay", "Оплат в день", 3).inGroup(data).visibleWhen("source.mode=generated"),
                Setting.integer("contracts.count", "Договоров", 12).inGroup(data).visibleWhen("source.mode=generated"),
                Setting.of("changeShare", "Доля изменений за прогон", Type.DECIMAL, "0.1")
                        .describedAs("От 0 до 1: какая часть документов меняет сумму в каждом прогоне").inGroup(data),
                Setting.of("disappearShare", "Доля удалённых за прогон", Type.DECIMAL, "0.02").inGroup(data),
                Setting.bool("posted.only", "Только проведённые", true).inGroup(data),
                Setting.string("number.prefix", "Префикс номеров", "DEMO-").matching("[A-Z]{1,8}-")
                        .describedAs("Латиница и дефис в конце: DEMO-").inGroup(data),
                Setting.of("payments.purpose", "Назначение платежа", Type.TEXT,
                        "Оплата по договору {contract}\nза {month}").describedAs("{contract} и {month} подставляются")
                        .inGroup(data),

                Setting.table("payments.kinds", "Виды операций → вид платежа",
                                List.of(new Column("operation", "Вид операции в 1С"), new Column("kind", "Вид платежа")),
                                List.of(Map.of("operation", "ОплатаПокупателя", "kind", "RENT"),
                                        Map.of("operation", "ПоступлениеОбеспечения", "kind", "DEPOSIT"),
                                        Map.of("operation", "ПрочееПоступление", "kind", "OTHER")))
                        .inGroup(translation),
                Setting.choice("match.order", "Как искать договор", "number",
                                new Option("number", "Сначала номер и дата"), new Option("inn", "Сначала ИНН арендатора"))
                        .inGroup(translation),
                Setting.bool("accrual.vatIncluded", "НДС в сумме начисления", true).inGroup(translation),

                Setting.choice("fail.on", "Сломаться на шаге", "none", new Option("none", "Нигде"),
                                new Option("test", "Проверка"), new Option("fetch", "Чтение"),
                                new Option("translate", "Перевод"))
                        .inGroup(debug),
                Setting.integer("slow.ms", "Пауза на запись, мс", 0)
                        .describedAs("Чтобы успеть отменить прогон").inGroup(debug),
                Setting.of("bad.share", "Доля испорченных записей", Type.DECIMAL, "0")
                        .describedAs("Записи с неизвестным полем и дробной суммой — предупреждения в журнале")
                        .inGroup(debug),
                Setting.of("digest.cron", "Расписание сводки", Type.CRON, "0 0 9 * * MON")
                        .describedAs("Пример поля расписания: плагин только пишет его в журнал").inGroup(debug));
    }

    @Override
    public List<Preset> presets() {
        return List.of(
                new Preset("small", "Мало данных", "5 договоров, одна оплата в день",
                        Map.of("contracts.count", "5", "documents.perDay", "1"), null),
                new Preset("big", "Много данных", "200 договоров, 40 оплат в день",
                        Map.of("contracts.count", "200", "documents.perDay", "40", "changeShare", "0.05"), null),
                new Preset("broken", "С ошибками", "Испорченные записи и медленное чтение",
                        Map.of("bad.share", "0.2", "slow.ms", "20"), null),
                new Preset("onec-stand", "1С: тестовый стенд", "OData базы test на localhost",
                        Map.of("source.mode", "http", "baseUrl", "http://localhost/test/odata/standard.odata"),
                        Map.of("payments.kinds", List.of(Map.of("operation", "ОплатаПокупателя", "kind", "RENT")))));
    }

    @Override
    public List<Stream> streams() {
        return List.of(
                Stream.of(PAYMENTS, "Оплаты", "0 0 * * * *", 45),
                Stream.of(ACTS, "Акты", "0 0 3 * * *", 62),
                Stream.of(CONTRACTS, "Договоры", null, 0),
                new Stream(TELEMETRY, "Телеметрия (без хранения сырья)", null, 7, false));
    }

    @Override
    public List<TargetUse> targets() {
        return List.of(TargetUse.of("accrual"), new TargetUse("payment", Mode.WEB_SPEC));
    }

    @Override
    public TestResult test(TestContext ctx) {
        Settings s = ctx.settings();
        if ("test".equals(s.string("fail.on"))) {
            throw new IntakeException("Проверка не прошла (имитация: «Сломаться на шаге» = «Проверка»)");
        }
        if (http(s)) {
            List<java.util.Map<String, Object>> orgs = ctx.http().odata(request(s, "Catalog_Организации")
                    .query("$select=Ref_Key,Description&$orderby=Ref_Key"));
            ctx.log().info("Организаций в 1С: " + orgs.size());
            return new TestResult("1С отвечает, организаций: " + orgs.size(), Map.of("organizations", orgs.stream()
                    .map(o -> new Option(String.valueOf(o.get("Ref_Key")), String.valueOf(o.get("Description"))))
                    .toList()));
        }
        ctx.log().info("Расписание сводки: " + s.string("digest.cron"));
        return new TestResult("Генератор готов: зерно " + s.integer("seed") + ", договоров " + s.integer("contracts.count"),
                Map.of("organizations", List.of(new Option("org-1", "ООО «Демо-Центр»"),
                        new Option("org-2", "ООО «Демо-Склад»"), new Option("org-3", "АО «Демо-Холдинг»"))));
    }

    @Override
    public void fetch(RunContext ctx) {
        if (http(ctx.settings())) {
            new OneCReader(ctx).read();
        } else {
            new Generator(ctx).read();
        }
    }

    @Override
    public void translate(RawRecord record, TranslateContext ctx) {
        new Translator(ctx).translate(record);
    }

    static boolean http(Settings s) {
        return "http".equals(s.string("source.mode"));
    }

    static ReadHttp.Request request(Settings s, String entity) {
        return ReadHttp.Request.of(s.require("baseUrl"), entity).basic(s.string("username"), s.string("password"));
    }
}
