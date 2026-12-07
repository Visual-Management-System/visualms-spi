# visualms-spi

Contracts for visualms plugins: report metrics, raw values, report data with the viewer's permissions, widget types,
data intake from outside systems. No dependencies, Java 17. A third-party developer builds a plugin against this library and sees neither the database
nor the core classes.

## Plugin

- the jar goes into the server's `plugins` folder;
- `META-INF/services/ru.visualms.spi.VisualmsPlugin` — the name of the class implementing `VisualmsPlugin`;
- the jar manifest states the SPI version it was built against: `Visualms-Spi-Version: 1.0.0`;
- metrics — `MetricSource` (descriptions) + `MetricCalculator` (calculation from `ReportData`), codes prefixed with
  the plugin id;
- widgets — `WidgetType`: a static package inside the jar, rendered in an isolated iframe by the function
  `render(data, el, lib)`;
- what the plugin does — `VisualmsPlugin.kinds()` (since 1.5): `METRICS` (the default), `PULL`, `TARGET`;
- ready reports — `ReportTemplate` (since 1.3): the core makes each a draft report for the report editors once, applies
  a newer template version to a report nobody changed, never overwrites an edited one nor recreates a deleted one.

## Data intake (since 1.5)

A plugin brings data of an outside system (an accounting system, a cash register service…) into visualms; the core
does not know what the system is. Package `ru.visualms.spi.intake`.

- **Settings.** `settings()` declares `Setting`s with defaults (text, number, choice, secret, URL, cron, table of
  mappings); `presets()` offers ready sets of values for typical sources. An administrator edits them per instance
  in the admin panel; one plugin may be connected several times (`multipleInstances()`). The core stores only the
  values that differ from the default, so newer defaults reach existing instances.
- **Check.** `test(TestContext)` reaches the source and may return lists of choices for settings
  (`Setting.choiceFrom`).
- **Read (`PULL`).** `fetch(RunContext)` reads one of its `streams()` for the run's `Period` through `ReadHttp`
  (GET only, JSON, OData paging) and puts raw records: stream, key, date, JSON (`RawRecords.put`). A record whose
  content did not change is not stored again. `complete(stream, period)` after a full read lets the core see what is
  gone from the source. `State` keeps a cursor between runs.
- **Translate (`TARGET`).** `translate(RawRecord, TranslateContext)` turns one raw record into records of the core's
  targets (`accrual`, `payment`, `lease`…, described by the core as `TargetInfo`). The plugin builds a `Submission`
  in full: its own key, the fields, the ordered conditions to find the matching entity, references to other records
  by the plugin's keys. The plugin never reads the core's data: the core runs the conditions itself.
- **Merge requests.** The core compares a submission with what it has and makes a merge request; a person approves
  it on the entity's page (`Mode.WEB_SCOPE`, always the start) or the client's auto-approval rule does
  (`Mode.WEB_SPEC`). The plugin only proposes a mode in `targets()`.

The source is only read: `ReadHttp` has no other method, and a plugin must not write to it by any other means.

## Versions

`major.minor.patch`, the artifact version equals `Spi.VERSION`.

| What changed | What to bump |
|---|---|
| a contract changed or was removed — old plugins break | major |
| something was added (a method with a default implementation, a type, a raw value) | minor |
| a fix that does not change contracts | patch |

The core loads a plugin if the major version matches and the plugin's minor is not newer than the core's
(`Spi.compatible`); patch does not matter. An incompatible plugin is not loaded, and the reason is shown in the admin
panel.

## Build

```
./mvnw -o install
```

After changes — `install` here, then build the visualms backend.

## Example

`examples/kpi` — a plugin on 1.2: WAULT by area and by income, the renewal rate of the last 12 months, the aging of
the debt. Build it after `install` here: `./mvnw -o -f examples/kpi/pom.xml package`; the jar goes into `plugins`.

`examples/intake-demo` — a test plugin of data intake on 1.5: a setting of every type (with groups, conditional
visibility, a pattern, choices read by «Проверить», a table of mappings), four presets, four streams (dated with a
schedule, a dictionary, one without raw records) and the targets `accrual` and `payment`. It makes up 1C-like
documents from a seed — each run changes a share of them and drops a few — or reads a real 1C OData service; the
«Отладка» (debugging) settings make it fail, slow down or submit bad records on purpose. Build:
`./mvnw -o -f examples/intake-demo/pom.xml package`.

## Changes

- **1.5.0** — data intake (`ru.visualms.spi.intake`): `VisualmsPlugin.kinds()` (`METRICS`, `PULL`, `TARGET`),
  `settings()`, `presets()`, `multipleInstances()`, `streams()`, `targets()`, `test`, `fetch`, `translate`;
  `Setting`, `Settings`, `Preset`, `Stream`, `Period`, `RunContext`, `TestContext`, `TestResult`, `State`,
  `RawRecords`, `RawRecord`, `ReadHttp`, `RunLog`, `TargetInfo`, `TargetUse`, `Mode`, `Submission`,
  `TranslateContext`, `IntakeException`. A plugin of an older SPI does metrics only, as before.
- **1.4.0** — the building's gross area: `BuildingInfo.grossArea` (GBA, m², as entered on the building's card; null when
  not entered), the older constructor kept; the core's raw value `gross_area` and the metric `occupancy.gba`.
- **1.3.0** — ready reports: `ReportTemplate` (code, title, version, scope, widgets of catalog metrics) and
  `VisualmsPlugin.reportTemplates()`.
- **1.2.0** — data for portfolio KPIs:
  - `LeaseInfo` is one per lease and unit over all its approved versions and tells the lessee, the signing date, the
    planned end, how the lease ends (`EndReason`), how it is renewed (`RenewalKind`: amendment, auto-renewal, a new
    lease of the same lessee), the lease it follows, the monthly rent, industries and the tenant type; `yearsLeft`;
  - `UnitInfo.activeFrom / activeTo`, `existedOn`;
  - `ReportData.raw(name, filters, LocalDate at)` — a stock as of any day; `ReportData.deals()` — open deals
    (`DealInfo`);
  - `Filter.OVERDUE_BUCKET` (`bucket="8-14"`, `"32+"`, `"current"`, `DEFAULT_BUCKETS`) and `Filter.SECURITY_KIND`,
    raw values only (`Filter.rawOnly`).

  The records the core fills got their new components at the end and keep the older constructors.
- **1.1.0** — `Visualization.CUSTOM` (a custom widget: an ECharts template, a report script or a plugin widget type).
- **1.0.0** — first version: metrics, raw values, `ReportData`, widget types, `VisualmsPlugin`.

## License

[Apache License 2.0](LICENSE): plugins built on this SPI may be written and distributed under any terms, including
proprietary ones. The license covers only the SPI contracts, not the visualms core.
