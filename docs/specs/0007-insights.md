# Module Spec: `:insights` — Level B Glycemic Metrics, Trend, and Alerts (`full` only)

- **Status:** Approved (2026-12-15) — EP03 part (target range, 24-hour TIR, app-computed delta and trend); EP05 adds TBR/TAR/GMI/AGP, and the alerts come with the Forecast, What-if & Predictive Alerts epic ([D190](../journal.md); [T07.1](../tasks/C07/T07.1-insights-tir-gmi-and-agp.md), [T07.3](../tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md))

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
- **Time weighting:** the window is cut into 288 five-minute slots; a slot with at least one reading takes the newest one (overlapping channels count once, [D142](../journal.md)). TIR = slots with `low ≤ value ≤ high` ÷ slots with a reading, rounded to a whole percent (bounds inclusive as in the consensus definition, `research`, same source).
- **Coverage** = slots with a reading ÷ 288. Result: `TimeInRange(percent, coverage, belowShare, aboveShare)` (the unrounded shares of slots with a reading below and above the range, for the watch feed's `tirLow`/`tirHigh`, T11.35), or `NoData` when no slot has a reading.
- TBR/TAR, GMI, AGP, and longer windows come in EP05 (T07.1).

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

### 5. Glucose alerts (`GlucoseAlertEvaluator`, `RunGlucoseAlertsUseCase`, T07.3)

Rules and defaults follow [research 0012 Part A](../research/0012-glucose-alerts-and-forecast-behaviour.md) ([D323](../journal.md)); the module emits commands, `:app-full` posts notifications (T11.50).

- `GlucoseAlertEvaluator` is a pure in-memory state machine: `evaluate(window, latest, range, nowMs)` returns `AlertCommand`s, `acknowledge(kind, nowMs)` records the user's acknowledgement. `RunGlucoseAlertsUseCase` takes a `Flow<Unit>` of triggers (data changes and background ticks, mapped by the app), reads the last 3 hours of standard-visible readings (`IMPLAUSIBLE` and soft-deleted excluded by `GlucoseRepository`), the newest reading and the stored target range, and emits the commands. An unset range gives no low or high alert (the default range is not used).
- `AlertCommand.Post(kind, params, code)` with `kind` in `LOW`, `HIGH`, `NO_DATA`, stable `code` (`alert.low`, `alert.high`, `alert.no_data`) and typed `AlertParams` (current value, status, reading time, bound; or last reading time and minutes without data); `AlertCommand.Clear(kind)`. No text and no health values in logs.
- Low: the first reading below `TargetRange.low` (`LO` counts as below) starts an episode and posts; it re-posts every 5 minutes until acknowledged; after acknowledgement one re-alert per `lowRealertMinutes` (5–60 or off, default 20) counted from the later of the last post and the acknowledgement.
- High: the same for readings above `TargetRange.high` (`HI` counts as above); `highRealertMinutes` 60–180 or off (default off); `highFirstAlertDelayMinutes` 0–60 (default 0) posts only once readings have stayed above that long, counted from the start of the current run above the bound.
- Re-arm: an episode ends after at least 15 minutes of readings on the in-range side of that bound (no value margin); a shorter dip back does not end it. The notification is cleared when a posted episode ends or the range is removed.
- No data: when the newest reading is older than `noDataMinutes` (15–60 or off, default 20; [spec 5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)) it posts, re-posts every 5 minutes until acknowledged, then every 30 minutes while the gap lasts, and clears on the next reading. It is evaluated on every trigger.
- `AlertSettings` holds these values with their defaults; its storage and screen come with UI spec 0017.
- State lives in memory only: after a process restart an ongoing episode starts again (at most one extra alert).

## Constraints

- Pure KMP Level B module: zero Android imports, zero `:core:data` or Level F dependencies, `Clock` from `:core:common`, zero health-data logging; absent from `:app-store` (`checkModuleDependencies`, T02.2).
- Outputs are values and codes; all text is rendered by `:ui-full` ([ADR 0004](../adr/0004-shared-level-a-ui-and-localization.md) amendment).

## Out of Scope

- TBR/TAR/GMI/AGP (EP05: T07.1); alert settings storage and screen (UI spec 0017); notification posting (T11.50).
- Forecasts, What-if, and anything dose-related (Level F, `:forecast`).
