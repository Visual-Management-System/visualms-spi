package ru.visualms.examples.intake;

import java.util.Map;

import ru.visualms.spi.intake.Period;
import ru.visualms.spi.intake.RawRecord;
import ru.visualms.spi.intake.ReadHttp;
import ru.visualms.spi.intake.RunContext;
import ru.visualms.spi.intake.Settings;

/**
 * Reads 1C:Accounting 3.0 over OData as it is: bank receipts, sales of services, contracts — to see real raw records
 * in the core. The documents are put without changes; the translation of this plugin expects the generated shape, so
 * real documents mostly give warnings: translating 1C properly is the job of the 1C plugin.
 */
final class OneCReader {

    private final RunContext ctx;
    private final Settings s;

    OneCReader(RunContext ctx) {
        this.ctx = ctx;
        this.s = ctx.settings();
    }

    void read() {
        Period p = ctx.period();
        String entity;
        String query;
        switch (ctx.stream()) {
            case IntakeDemoPlugin.PAYMENTS -> {
                entity = "Document_ПоступлениеНаРасчетныйСчет";
                query = dated(p) + "&$expand=Контрагент,ДоговорКонтрагента";
            }
            case IntakeDemoPlugin.ACTS -> {
                entity = "Document_РеализацияТоваровУслуг";
                query = dated(p) + "&$expand=Контрагент,ДоговорКонтрагента";
            }
            case IntakeDemoPlugin.CONTRACTS -> {
                entity = "Catalog_ДоговорыКонтрагентов";
                query = "$orderby=Ref_Key&$expand=Owner";
            }
            default -> {
                ctx.log().info("В 1С нет потока «" + ctx.stream() + "» — пропущено");
                return;
            }
        }
        ReadHttp.Request request = IntakeDemoPlugin.request(s, entity).query(query + "&$format=json");
        int[] n = {0};
        ctx.http().odata(request, page -> {
            for (Map<String, Object> row : page) {
                if (ctx.cancelled()) {
                    return;
                }
                RawRecord r = new RawRecord(ctx.stream(), String.valueOf(row.get("Ref_Key")), null, row);
                ctx.records().put(ctx.stream(), r.key(), r.date("Date"), row);
                n[0]++;
            }
        });
        if (!ctx.cancelled()) {
            ctx.records().complete(ctx.stream(), p);
        }
        ctx.log().info("Прочитано из 1С: " + n[0]);
    }

    private static String dated(Period p) {
        return "$filter=Date ge datetime'" + p.from() + "T00:00:00' and Date le datetime'" + p.to()
                + "T23:59:59'&$orderby=Ref_Key";
    }
}
