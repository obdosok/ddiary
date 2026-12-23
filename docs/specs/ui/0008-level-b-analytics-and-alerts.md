# UI Spec 0008: Level B Analytics (Period Metrics and AGP)

- **Status:** Approved (2026-12-20)
- **Epic:** [EP05](../../epics.md#ep05--full-edition-level-b-analytics--alerts)
- **Functional spec:** [docs/spec.md 6.9](../../spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only), [5.1](../../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)
- **Module spec:** [`:insights` spec §5](../0007-insights.md), [docs/specs/0006-ui-core.md](../0006-ui-core.md)
- **Edition / Level:** Level B (`full` only); the screen and its bottom-bar destination are absent from `:app-store` at build time
- **Prototype:** [UI prototype v13](prototype/README.md) (approved 2026-12-20, [D369](../../journal.md)), edition `full`, the Analytics tab, with the bar switches for analytics data (full, sparse, none), consensus goals and the AGP outer band. Alert and notification settings are not here: they belong to the Forecast epic's UI spec 0017 ([D190](../../journal.md)). The file name keeps "alerts" so that existing links stay valid ([D366](../../journal.md)).

---

## 1. Purpose and Entry Points

- **Purpose:** in the owner's `full` build, show how glucose went over the last 7, 14, 30 or 90 days in the international consensus format ([research 0014](../../research/0014-glycemic-metrics-and-agp.md), `research`): time in five ranges, mean, GMI, variability (CV), sensor coverage, and the 24-hour AGP. It describes recorded readings only: no forecast, no advice, no dose.
- **Entry points:** the Analytics destination of the `full` bottom bar (Home · History · ＋ · Analytics · Settings, [UI spec 0013](0013-home-and-app-shell.md)). No arguments.

## 2. Fields and Validation

| Element | Control | Default | Rules | Mapping |
| :--- | :--- | :--- | :--- | :--- |
| Title | Screen heading "Analytics" | — | — | — |
| Period chips | Four single-select chips "7 days", "14 days", "30 days", "90 days" | The saved period; 14 days when none is saved | A tap selects the chip, saves the period and recomputes; the selected chip is marked by check and container colour | `AnalyticsPeriod`, `LevelBSettingsStore.saveAnalyticsPeriod` |
| Period line | One meta line: "1 Dec – 14 Dec · sensor 84% of the time · 13 days with data" | — | Dates are the local dates of the window start and of now; percentages whole | `windowStartUtcMs`, `windowEndUtcMs`, `coverage`, `daysWithData` |
| Low-data card | Card on the high container colour | Hidden | Only for `LOW_COVERAGE`: "Not enough data: the sensor ran 63% of the period; reliable metrics need at least 70%. The numbers below use what there is." | `Sufficiency.LOW_COVERAGE` |
| Short-period card | Card on the surface container colour | Hidden | Only for `SHORT_PERIOD`: "7 days is shorter than the recommended 14; the metrics can change a lot from week to week." | `Sufficiency.SHORT_PERIOD` |
| Range bands | Card "Time in ranges, {unit}": a vertical stacked bar (very high on top, very low at the bottom) and five rows, each with name, range, and share | — | Rows: Very high "> 250", High "> {high}", In range "{low}–{high}", Low "< {low}", Very low "< 54" in the display unit, with the user's target range. Shares: very high = `veryHigh`; high = `above − veryHigh`; in range = `inRange`; low = `below − veryLow`; very low = `veryLow`. Each share is rounded on its own to whole percent; a share above 0 that rounds to 0 shows "<1%". A segment of 0 is not drawn; any other segment is at least 4 dp high. Segment colours: very high and very low `rangeHigh`/`rangeLow`, high and low the same at 55%, in range `dataGlucose` at 30% over the card surface ([D371](../../journal.md)) | `PeriodMetrics` bands, `TargetRange` |
| Consensus goals | Small grey text under each row's share and in the CV tile: "goal > 70%" (in range), "goal < 4% together" (low and very low), "goal < 1%" (very low), "goal < 25% together" (high and very high), "goal < 5%" (very high), "goal ≤ 36%" (CV) | Shown | Shown always: references from the consensus for most adults with type 1 diabetes ([research 0014](../../research/0014-glycemic-metrics-and-agp.md), `research`; owner [D367](../../journal.md)). The three goals tied to 70–180 (in range, low together, high together) are shown only when the target range is 70–180 mg/dL; the very low, very high and CV goals always. Never coloured as pass or fail, never a call to act | Constants in `:ui-full` |
| Mean tile | Tile "Mean", value in the display unit, unit in the meta line | — | mg/dL whole, mmol/L one decimal | `meanMgDl` |
| GMI tile | Tile "GMI", "7.1%" and "54 mmol/mol" in the meta line | — | `%` one decimal, mmol/mol whole; when `gmiPercent` is `null`: "—" and "needs 10 days of data". Never called A1C or HbA1c | `gmiPercent`, `gmiMmolPerMol` |
| CV tile | Tile "Variability", "29%", meta "CV" | — | Whole percent | `cvPercent` |
| AGP card | Card "AGP: all days of the period on one 24 hours", a chart and a legend | — | x: local time 00–24 with labels 00, 06, 12, 18, 24; y: the display unit from 40 mg/dL to max(250 mg/dL, highest 95th percentile); the median as a line, the 25–75 band, the 5–95 band lighter (owner [D367](../../journal.md)); dashed lines at the user's target bounds with their values; an empty bin breaks the line and bands (gap, no interpolation). Legend: "median", "25–75%", "5–95%", "target range". Not interactive | `AmbulatoryGlucoseProfile`, `AGP_OUTER_PERCENTILE`, `TargetRange` |
| AGP empty note | Text inside the AGP card instead of the chart | Hidden | When every bin is empty: "The profile needs readings from at least 5 days at each time of day." | `agp` |
| Daily-balance ISF card (T08.26, Level F, [D456](../../journal.md)) | Card "Daily-balance ISF" under the AGP card | — | Always the last 90 ended days, whatever period chip is chosen. Under the title "mmol/L per 1 U · days from 4:00 to 4:00" and a legend. Chart: a pale dot per valid day and a strong line for the 10-day median; the line breaks where there is no median and is never drawn across a gap; y from 0 to twice the highest median or the highest day, whichever is lower, a dot above it sits at the top edge; month or date labels under it. Below it "Insulin per day, U": one bar per day, basal at the bottom and bolus on top, on the same x axis, also for dropped days. Then: "Approximate: it depends on logged food and on basal insulin. Days with incomplete data are left out." Not interactive, no range colours, no verdict on a rise or a fall | `DailyBalanceIsfService` ([spec 0011](../0011-model.md) Behavior 15) |
| Daily-balance ISF notes | Text inside the card instead of the ISF chart | Hidden | Fewer than 5 valid days: "Needs at least 5 days with food, bolus and sensor data." No carb factor: "Needs a carb factor or body weight in Model parameters." The insulin bars stay in the first case when there is any insulin | — |
| Footer | Meta text at the end | — | "A description of recorded data, not treatment advice. GMI is a CGM estimate, not a lab HbA1c. Definitions follow the international CGM consensus." | — |

- **Derived values:** unit conversion through `DisplayUnit` and rounding only; every number comes from `:insights` (`ObservePeriodMetricsUseCase`). The UI computes no metric.
- **Submission rules:** none; the period chip is the only input and it saves at once.

## 3. States (Empty, Loading, Error, Success)

- **Empty (`NO_DATA`):** chips, then one card "No sensor data in the last {N} days" with "Analytics appears once CGM readings arrive."; no period line, bands, tiles or AGP.
- **Loading:** on first open, the chips and a linear progress indicator under them, nothing else. On a period change, the previous result stays visible with the indicator until the new result replaces it. Chips stay enabled; a newer choice replaces the pending computation.
- **Error:** a failed read shows the banner "Couldn't load analytics." with "Retry" (collects the result again, which recomputes) and keeps the last result if there was one.
- **Daily-balance ISF card:** it loads on its own and never delays or hides the other elements: a progress line inside the card on the first load; a failed read shows "Couldn't load this card." with "Retry" inside it. It is shown in every state of the metrics, also in `NO_DATA`. It recomputes with `refresh()` and not on a period change.
- **Success:** the elements of section 2 in that order. The use case recomputes on each return to the screen (`refresh()` on resume, not on the first resume, which the first collection already covers), so a new day of readings appears without a restart.

## 4. Dialogs and Modals

None.

## 5. Navigation

- **Inbound:** the Analytics bottom-bar destination of the `full` shell.
- **Outbound:** the other bottom-bar destinations; system back follows the shell's rule ([UI spec 0013](0013-home-and-app-shell.md)).
- **State preservation:** the period is saved in Level B settings, so it survives rotation, process death and restarts; the scroll position survives rotation.

**Planned files (D124)**

| Module | File responsibility |
| :--- | :--- |
| `:insights` | `AnalyticsPeriod`, `PeriodMetrics`, `AmbulatoryGlucoseProfile`, `ObservePeriodMetricsUseCase` and the `LevelBSettingsStore` period methods (T07.1) |
| `:ui-full` | `AnalyticsViewModel` and `AnalyticsUiState`, `AnalyticsSource` (port over the `:insights` use cases) and its adapter `InsightsAnalyticsSource`, `AnalyticsScreen` (layout and states), `PeriodChips`, `RangeBandsCard` (bar, rows and goals), `AnalyticsTiles`, `AgpChart` and `AgpDrawing` (Canvas drawing), `AnalyticsFormat` and `AgpFormat` (pure helpers), `analytics_` strings (T10.80) |
| `:app-full` | the use case construction, the `SharedPreferencesLevelBSettingsStore` period methods, and the Analytics destination in the shell (T11.12) |
| tests | `:insights` JVM tests; Compose UI tests in `:ui-full` for each sufficiency state, an empty AGP bin, the goals rule, and both units |

## 6. String Keys for Localization

| String key | English (`en`) | Russian (`ru`) | Notes |
| :--- | :--- | :--- | :--- |
| `analytics_title` | Analytics | Аналитика | Heading and bottom-bar label |
| `analytics_period_days` | %1$d days | %1$d дн | Chip; `%1$d` = 7, 14, 30, 90 |
| `analytics_period_line` | %1$s – %2$s · sensor %3$d%% of the time · %4$d days with data | %1$s – %2$s · сенсор %3$d%% времени · %4$d дн с данными | Local dates, coverage, days |
| `analytics_low_coverage` | Not enough data: the sensor ran %1$d%% of the period; reliable metrics need at least 70%%. The numbers below use what there is. | Мало данных: сенсор работал %1$d%% периода, для надёжных показателей нужно не меньше 70%%. Цифры ниже — по тому, что есть. | Low-data card |
| `analytics_short_period` | 7 days is shorter than the recommended 14; the metrics can change a lot from week to week. | 7 дней — меньше рекомендованных 14; показатели могут сильно меняться от недели к неделе. | Short-period card |
| `analytics_no_data_title` | No sensor data in the last %1$d days | Нет данных сенсора за %1$d дн | Empty card |
| `analytics_no_data_body` | Analytics appears once CGM readings arrive. | Аналитика появится, когда придут показания CGM. | Empty card |
| `analytics_load_error` | Couldn't load analytics. | Не удалось загрузить аналитику. | Banner |
| `analytics_retry` | Retry | Повторить | Banner action |
| `analytics_bands_title` | Time in ranges, %1$s | Время по диапазонам, %1$s | `%1$s` = unit |
| `analytics_band_very_high` | Very high | Очень высоко | Row |
| `analytics_band_high` | High | Высоко | Row |
| `analytics_band_in_range` | In range | В целевом диапазоне | Row |
| `analytics_band_low` | Low | Низко | Row |
| `analytics_band_very_low` | Very low | Очень низко | Row |
| `analytics_band_above` | > %1$s | > %1$s | Row range |
| `analytics_band_between` | %1$s–%2$s | %1$s–%2$s | Row range |
| `analytics_band_below` | < %1$s | < %1$s | Row range |
| `analytics_share` | %1$d%% | %1$d%% | Row share |
| `analytics_share_under_one` | <1%% | <1%% | Share above 0 that rounds to 0 |
| `analytics_goal_in_range` | goal > 70%% | цель > 70%% | Consensus reference |
| `analytics_goal_low_together` | goal < 4%% together | цель < 4%% вместе | Low row |
| `analytics_goal_very_low` | goal < 1%% | цель < 1%% | Very low row |
| `analytics_goal_high_together` | goal < 25%% together | цель < 25%% вместе | High row |
| `analytics_goal_very_high` | goal < 5%% | цель < 5%% | Very high row |
| `analytics_goal_cv` | goal ≤ 36%% | цель ≤ 36%% | CV tile meta |
| `analytics_mean` | Mean | Средняя | Tile |
| `analytics_gmi` | GMI | GMI | Tile; never A1C |
| `analytics_gmi_percent` | %1$s%% | %1$s%% | One decimal, locale separator |
| `analytics_gmi_mmol_mol` | %1$d mmol/mol | %1$d ммоль/моль | Tile meta |
| `analytics_gmi_needs_days` | needs 10 days of data | нужно 10 дн данных | Tile meta when `null` |
| `analytics_no_value` | — | — | Tile value when `null` |
| `analytics_cv` | Variability | Колебания | Tile; the meta line keeps "CV" ([D372](../../journal.md)) |
| `analytics_cv_meta` | CV | CV | Tile meta |
| `analytics_agp_title` | AGP: all days of the period on one 24 hours | Профиль AGP: все дни периода на одних сутках | Card |
| `analytics_agp_median` | median | медиана | Legend |
| `analytics_agp_inner` | 25–75%% | 25–75%% | Legend |
| `analytics_agp_outer` | %1$d–%2$d%% | %1$d–%2$d%% | Legend; from `AGP_OUTER_PERCENTILE` |
| `analytics_agp_target` | target range | целевой диапазон | Legend |
| `analytics_agp_empty` | The profile needs readings from at least 5 days at each time of day. | Для профиля нужны показания минимум за 5 дней в каждое время суток. | AGP empty note |
| `analytics_agp_description` | Glucose profile over %1$d days: median lowest %2$s at %3$s, highest %4$s at %5$s | Профиль глюкозы за %1$d дн: медиана ниже всего %2$s в %3$s, выше всего %4$s в %5$s | Chart accessibility label; values with unit, local times |
| `analytics_band_description` | %1$s, %2$s, %3$s | %1$s, %2$s, %3$s | Row accessibility label: name, range, share (and goal when shown) |
| `analytics_isf_title` | Daily-balance ISF | Балансовый ISF | Card |
| `analytics_isf_subtitle` | %1$s per 1 U · days from 4:00 to 4:00 | %1$s на 1 ед · сутки с 4:00 до 4:00 | `%1$s` = unit |
| `analytics_isf_day` | one day | один день | Legend |
| `analytics_isf_median` | 10-day median | медиана за 10 дней | Legend |
| `analytics_isf_insulin` | Insulin per day, U | Инсулин за сутки, ед | Second chart |
| `analytics_isf_bolus` | bolus | болюс | Legend |
| `analytics_isf_basal` | basal | базал | Legend |
| `analytics_isf_note` | Approximate: it depends on logged food and on basal insulin. Days with incomplete data are left out. | Приблизительно: зависит от записи еды и от базала. Дни с неполными данными пропущены. | |
| `analytics_isf_few_days` | Needs at least 5 days with food, bolus and sensor data. | Нужно хотя бы 5 дней с едой, болюсами и сенсором. | |
| `analytics_isf_no_carb_factor` | Needs a carb factor or body weight in Model parameters. | Нужен углеводный коэффициент или вес тела в параметрах модели. | |
| `analytics_isf_error` | Couldn't load this card. | Не удалось загрузить карточку. | with `analytics_retry` |
| `analytics_isf_description` | Daily-balance ISF, 10-day median: %1$s on %2$s, %3$s on %4$s | Балансовый ISF, медиана за 10 дней: %1$s на %2$s, %3$s на %4$s | Accessibility label: the first and the last median with their dates |
| `analytics_footer` | A description of recorded data, not treatment advice. GMI is a CGM estimate, not a lab HbA1c. Definitions follow the international CGM consensus. | Описание записанных данных, не совет по лечению. GMI — оценка по CGM, не лабораторный HbA1c. Определения — международный консенсус по CGM. | Footer |

*(Level B copy lives in `:ui-full` resources, [ADR 0004](../../adr/0004-shared-level-a-ui-and-localization.md) amendment, D121.)*

## 7. Accessibility

- **Content descriptions:** each band row reads as one item, for example "In range, 70 to 180 mg/dL, 69 percent, goal more than 70 percent"; the stacked bar is not focusable (the rows carry it); the AGP chart reads `analytics_agp_description`; tiles read title, value and meta.
- **Touch targets:** chips and Retry at least 48 dp.
- **Dynamic text:** at `fontScale >= 1.3` the three tiles stack (above it a label or value no longer fits a third of a 360 dp screen, [D372](../../journal.md)) into one column, row ranges wrap under the names, and the AGP keeps its height.
- **Semantics:** the heading is a heading; the low-data and short-period cards and the error banner are announced (live region); bands are named in text, never by colour alone.

## 8. Edition and Level of Every Element

| UI element | Level | Edition | Owner module | Notes |
| :--- | :---: | :---: | :--- | :--- |
| Analytics destination | B | `full` only | `:ui-full`, `:app-full` shell | Absent from `store` at build time |
| Period chips and period line | B | `full` only | `:ui-full` | Period saved in Level B settings |
| Low-data and short-period cards | B | `full` only | `:ui-full` | Consensus data rules (`research`) |
| Range bands and consensus goals | B | `full` only | `:ui-full` | Goals are references, never pass or fail, never advice |
| Mean, GMI and CV tiles | B | `full` only | `:ui-full` | GMI never called A1C |
| AGP chart | B | `full` only | `:ui-full` | Descriptive, not interactive |
| Footer | B | `full` only | `:ui-full` | Not treatment advice |
