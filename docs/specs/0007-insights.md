# Module Spec: `:insights` — Level B Glycemic Metrics, Trend, and Alerts (`full` only)

- **Status:** Approved (2026-12-15) — EP03 part (target range, 24-hour TIR, app-computed delta and trend); the EP05 period analytics (§5) and the §2 carry-forward are a Draft (2026-12-20, EP05 lead, [D366](../journal.md)), and the alerts come with the Forecast, What-if & Predictive Alerts epic ([D190](../journal.md); [T07.1](../tasks/C07/T07.1-insights-tir-gmi-and-agp.md), [T07.3](../tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md))

Level B KMP module (`com.ddiary.insights`, `full` only) depending only on `:diary`, `:core:domain`, and `:core:common` ([architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android)). It reads glucose only through `:diary` read ports and never depends on `:core:data` ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). See [docs/spec.md 2.3](../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), and [6.9](../spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only).

## Why

- The daily `full` build needs the target range, range colours, a trend when the source sends none, and a 24-hour TIR tile ([D123](../journal.md), [D139](../journal.md)); these interpret glucose, so they stay out of Level A and `:app-store`.
- Everything here **describes** recorded readings. Nothing predicts, recommends, or mentions a dose.

## Public Types & Behavior (`com.ddiary.insights`)

### 1. Target range (`TargetRange`, `LevelBSettingsStore`, `ObserveTargetRangeUseCase`, `UpdateTargetRangeUseCase`)

- `TargetRange(low, high)` holds two `GlucoseValue`s ([T01.3](../tasks/C01/T01.3-fix-glucose-value-mmol-rounding.md)). Default **70–180 mg/dL** (`research`: the international consensus target range for time in range, Battelino et al., Diabetes Care 2019, doi:10.2337/dci19-0028).
- Validation: both bounds inside the plausible range (30–500 mg/dL, spec 2.2), `low < high`. Nothing else is enforced: the range is the user's choice and is never presented as a recommendation.
- **Storage — owner decision.** [ADR 0003](../adr/0003-storage.md) keeps Level B values out of `:core:data`. The range is the first of a small group of Level B settings (EP05 adds the target level, alert thresholds, the no-data alert interval, alert behaviour, and the analytics period), so the port is a Level B settings store declared here (`LevelBSettingsStore`), not a range-only one. Options (owner chose 1, [D143](../journal.md)):
  1. **Chosen:** `:app-full` implements the port with Android `SharedPreferences` (no new dependency, one small file, `full` only). `:app-store` never sees it.
  2. A Level B SQLDelight database module (`:data-b`, mirroring `:data-f`): a new module and migrations for a few settings; reconsidered at EP05 planning if alert history needs storing (moving the settings then is cheap).
  3. Amend ADR 0003 to allow Level B settings columns in `:core:data`: simplest code, but `:app-store`'s database would carry Level B values.
- The display unit only formats the range; stored values stay in mg/dL.

### 2. Time in range, 24 hours (`ObserveTimeInRangeUseCase`)

- Window: the last 24 hours ending now, recomputed when readings change and every 5 minutes.
- Readings: automatic standard-visible readings from `:diary` (`IMPLAUSIBLE` and deleted excluded); fingersticks do not count. `LO` counts as below the range, `HI` as above.
- **Time weighting:** the window is cut into 288 five-minute slots; a slot with at least one reading takes the newest one (overlapping channels count once, [D142](../journal.md)). A slot with no reading takes the value of the nearest earlier slot with a reading when that slot is at most 2 slots earlier (the §5 carry-forward, [T07.10](../tasks/C07/T07.10-tir-tile-carry-forward.md)). TIR = filled slots (own or carried value) with `low ≤ value ≤ high` ÷ filled slots, rounded to a whole percent (bounds inclusive as in the consensus definition, `research`, same source).
- **Coverage** = filled slots ÷ 288. Result: `TimeInRange(percent, coverage, belowShare, aboveShare)` (the unrounded shares of filled slots below and above the range, for the watch feed's `tirLow`/`tirHigh`, T11.35), or `NoData` when no slot is filled.
- TBR/TAR, GMI, AGP, and longer windows: §5.

### 3. App-computed delta and trend (`ObserveGlucoseTrendUseCase`)

- Used only when the latest reading has no source delta or trend (spec 2.3); a source trend always wins and is shown by Level A.
- **A factual 5-minute difference, never a fitted slope.** A regression or endpoint-tangent fit overshoots on sensor noise and on kinks in the curve and shows steep arrows on a flat line (`observation`: the owner's experience with a previous CGM app, where fits were replaced by this difference).
- Inputs: `OK` readings **of the latest reading's source channel** on the source's five-minute series, unsmoothed: the raw 5-minute difference of the grid trend rule of the owner's previous CGM app (diapilot `gridTrendReadout`, [D150](../journal.md)).
- Manual (fingerstick) readings never enter the channel, and there is no app trend while the newest reading is a fingerstick. When the newest automatic reading is `LO` or `HI` there is no trend (a flagged reading carries no measured value to difference).
- `delta5` = value(latest) − value(reading at latest − 5 min, within ±150 s), in mg/dL; no such reading → no delta and no trend (no interpolation over gaps). A single noisy reading moves the arrow; that is accepted.
- A future one-minute channel (own Libre 2 BLE with calibration) needs its own trend rule, decided when that channel lands; this rule is not applied to it unchanged.
- Freshness: no trend when the latest reading is older than 6 minutes (one missed 5-minute point), even though the header only turns stale at 15 minutes.
- Formatted in the display unit with a sign: whole mg/dL (`−4 mg/dL`) or one decimal mmol/L (`+0.2 mmol/L`).
- `TrendArrow` from `delta5` in mg/dL per 5 minutes (the xDrip+ display convention, not a clinical claim): |d| < 5 → `FLAT` (→); 5 ≤ |d| < 9 → `RISING` / `FALLING` (↗ ↘); 9 ≤ |d| < 18 → `RISING_FAST` / `FALLING_FAST` (↑ ↓); |d| ≥ 18 → `RISING_VERY_FAST` / `FALLING_VERY_FAST` (⇈ ⇊). No hysteresis.
- No extrapolation: the module never states where glucose will be.

### 4. Range status (`RangeStatus`)

- `BELOW`, `IN_RANGE`, `ABOVE` for a value against the current `TargetRange`; used for line colours and the header badge. `LO` is `BELOW`, `HI` is `ABOVE`.

### 5. Period analytics (EP05; `ObservePeriodMetricsUseCase`, `AnalyticsPeriod`, `PeriodMetrics`, `AmbulatoryGlucoseProfile`)

Definitions, thresholds and the data rules come from [research 0014](../research/0014-glycemic-metrics-and-agp.md) ([D365](../journal.md), [D366](../journal.md)). Like everything here, the result describes recorded readings only.

- **Period:** `AnalyticsPeriod` is 7, 14, 30 or 90 days (default 14). It is a Level B setting (`LevelBSettingsStore.observeAnalyticsPeriod()` / `saveAnalyticsPeriod(period)`, appended at the end of the port; `null` means the default). The window is `[now − N days, now)` by `Clock`.
- **Read:** one one-shot read per computation, `GlucoseRepository.readAutomaticSamplesBetween(fromUtcEpochMs, toUtcEpochMs): List<GlucoseSample>` ([`:diary` spec](0004-diary.md), T04.75). `GlucoseSample(utcEpochMs, utcOffsetSec, value, status)`, with `value` a `GlucoseValue`, holds only these columns. The read returns standard-visible automatic readings (manual, `IMPLAUSIBLE` and soft-deleted rows excluded) in `[from, to)`, ordered by event time then id, and is served by the `(timestamp_utc_ms, id)` index. The period result is not a reactive flow: `ObservePeriodMetricsUseCase` computes when it is collected, when the period or target range changes, and on `refresh()`, with the computation on the injected default dispatcher.
- **Slots:** the window is cut into five-minute slots counted back from `now` (288 a day, as §2). A slot takes its newest own reading (later id wins at the same instant). A slot with no own reading takes the value of the nearest earlier slot with an own reading when that slot is at most 2 slots earlier (10 minutes), so a 15-minute source and timing jitter are not counted as missing. Carried values never carry on, and nothing is carried across a longer gap. A slot with a value is *filled*.
- **Bands** (shares of filled slots, unrounded; the UI rounds): `inRange` = `low ≤ value ≤ high` of the user's `TargetRange`; `below` = `value < low` or `LO`; `veryLow` = the part of `below` under 54 mg/dL, plus `LO`; `above` = `value > high` or `HI`; `veryHigh` = the part of `above` over 250 mg/dL, plus `HI`. 54 and 250 mg/dL are fixed consensus thresholds, not settings. `below + inRange + above = 1`.
- **Mean and CV:** the mean and the population standard deviation of the filled slots' values (`LO` and `HI` enter with their stored value). `cv = sd / mean × 100`.
- **GMI:** `3.31 + 0.02392 × mean mg/dL` (%) and `12.71 + 4.70587 × mean mmol/L` (mmol/mol). It is present only when at least 2880 slots are filled (10 days of data); otherwise it is `null`. The UI never calls it A1C.
- **Coverage and sufficiency:** `coverage` = filled slots ÷ slots in the window; `daysWithData` = distinct local days (each sample's own offset) with an own reading, at most the period's days (the partial days at both window edges would otherwise count once more). `Sufficiency` is `NO_DATA` (no filled slot), `LOW_COVERAGE` (coverage under 0.70), `SHORT_PERIOD` (7 days, coverage at least 0.70) or `ENOUGH`. Metrics are still returned for `LOW_COVERAGE` and `SHORT_PERIOD`; the UI labels them.
- **AGP:** local time of day = `utcEpochMs + utcOffsetSec`, into 96 bins of 15 minutes, pooled over the period from slots with an own reading (no carried values). Each bin has the 5th, 25th, 50th, 75th and 95th percentiles (linear interpolation between closest ranks) of its values in mg/dL. A bin whose values come from fewer than 5 distinct local days is empty. There is no smoothing. The outer pair is one constant (`AGP_OUTER_PERCENTILE = 5`) (5–95, owner [D367](../journal.md)); 10/90 would be a one-line change.
- **Result:** `PeriodMetrics(period, targetRange, windowStartUtcMs, windowEndUtcMs, sufficiency, coverage, daysWithData, filledSlots, inRange, below, veryLow, above, veryHigh, meanMgDl, cvPercent, gmiPercent, gmiMmolPerMol, agp)`; when nothing is filled, `sufficiency = NO_DATA`, shares, coverage and counts are 0, `meanMgDl`, `cvPercent` and the GMI values are `null`, and all 96 AGP bins are empty, so consumers check `sufficiency` first.
- **Consensus goals** (for example TIR above 70 %) are not part of the result; the screen shows them as small grey references ([UI spec 0008](ui/0008-level-b-analytics-and-alerts.md), owner [D367](../journal.md)).

## Constraints

- Pure KMP Level B module: zero Android imports, zero `:core:data` or Level F dependencies, `Clock` from `:core:common`, zero health-data logging; absent from `:app-store` (`checkModuleDependencies`, T02.2).
- Outputs are values and codes; all text is rendered by `:ui-full` ([ADR 0004](../adr/0004-shared-level-a-ui-and-localization.md) amendment).

## Out of Scope

- Alerts and the "no glucose data" alert (T07.3, Forecast epic, D190).
- Hypoglycaemia events, LBGI/HBGI and time in tight range (research 0014).
- Forecasts, What-if, and anything dose-related (Level F, `:forecast`).
