# Module Spec: `:insights` — Level B Glycemic Metrics, Trend, and Alerts (`full` only)

- **Status:** Draft — EP03 part (target range, 24-hour TIR, app-computed delta and trend); EP05 adds TBR/TAR/GMI/AGP and the alerts ([T07.1](../tasks/C07/T07.1-insights-tir-gmi-and-agp.md), [T07.3](../tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md))

Level B KMP module (`com.ddiary.insights`, `full` only) depending only on `:diary`, `:core:domain`, and `:core:common` ([architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android)). It reads glucose only through `:diary` read ports and never depends on `:core:data` ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). See [docs/spec.md 2.3](../spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), and [6.9](../spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only).

## Why

- The daily `full` build needs the target range, range colours, a trend when the source sends none, and a 24-hour TIR tile ([D123](../journal.md), [D139](../journal.md)); these interpret glucose, so they stay out of Level A and `:app-store`.
- Everything here **describes** recorded readings. Nothing predicts, recommends, or mentions a dose.

## Public Types & Behavior (`com.ddiary.insights`)

### 1. Target range (`TargetRange`, `TargetRangeStore`, `ObserveTargetRangeUseCase`, `UpdateTargetRangeUseCase`)

- `TargetRange(low, high)` holds two `GlucoseValue`s ([T01.3](../tasks/C01/T01.3-fix-glucose-value-mmol-rounding.md)). Default **70–180 mg/dL** (`research`: the international consensus target range for time in range, Battelino et al., Diabetes Care 2019, doi:10.2337/dci19-0028).
- Validation: both bounds inside the plausible range (30–500 mg/dL, spec 2.2), `low < high`. Nothing else is enforced: the range is the user's choice and is never presented as a recommendation.
- **Storage — owner decision.** [ADR 0003](../adr/0003-storage.md) keeps Level B values out of `:core:data`, so the range is stored behind a `TargetRangeStore` port declared here. Options:
  1. **Recommended:** `:app-full` implements the port with Android `SharedPreferences` (no new dependency, one small file, `full` only). `:app-store` never sees it.
  2. A Level B SQLDelight database module (`:data-b`, mirroring `:data-f`): a new module and migrations for two numbers; worth it only once EP05 stores alert history.
  3. Amend ADR 0003 to allow Level B settings columns in `:core:data`: simplest code, but `:app-store`'s database would carry Level B values.
- The display unit only formats the range; stored values stay in mg/dL.

### 2. Time in range, 24 hours (`ObserveTimeInRangeUseCase`)

- Window: the last 24 hours ending now, recomputed when readings change and every 5 minutes.
- Readings: automatic standard-visible readings from `:diary` (`IMPLAUSIBLE` and deleted excluded); fingersticks do not count. `LO` counts as below the range, `HI` as above.
- **Time weighting:** the window is cut into 288 five-minute slots; a slot with at least one reading takes the newest one (overlapping channels count once, [D142](../journal.md)). TIR = slots with `low ≤ value ≤ high` ÷ slots with a reading, rounded to a whole percent (bounds inclusive as in the consensus definition, `research`, same source).
- **Coverage** = slots with a reading ÷ 288. Result: `TimeInRange(percent, coverage)`, or `NoData` when no slot has a reading.
- TBR/TAR, GMI, AGP, and longer windows come in EP05 (T07.1).

### 3. App-computed delta and trend (`ObserveGlucoseTrendUseCase`)

- Used only when the latest reading has no source delta or trend (spec 2.3); a source trend always wins and is shown by Level A.
- Inputs: the latest standard-visible automatic reading and the previous reading **of the same source channel** taken 3 to 15 minutes earlier. Without one, or when the latest reading is older than 15 minutes (stale), there is no trend.
- `delta5` = (latest − previous) ÷ minutes between them × 5, in mg/dL; formatted in the display unit with a sign (`+0.2 mmol/L`, `−4 mg/dL`).
- `TrendArrow` from the rate in mg/dL per minute (a display convention, not a clinical claim; thresholds for the owner to confirm): below 1 → `FLAT` (→); 1 to 2 → `RISING` / `FALLING` (↗ ↘); 2 to 3 → `RISING_FAST` / `FALLING_FAST` (↑ ↓); above 3 → `RISING_VERY_FAST` / `FALLING_VERY_FAST` (⇈ ⇊).
- No extrapolation: the module never states where glucose will be.

### 4. Range status (`RangeStatus`)

- `BELOW`, `IN_RANGE`, `ABOVE` for a value against the current `TargetRange`; used for line colours and the header badge. `LO` is `BELOW`, `HI` is `ABOVE`.

## Constraints

- Pure KMP Level B module: zero Android imports, zero `:core:data` or Level F dependencies, `Clock` from `:core:common`, zero health-data logging; absent from `:app-store` (`checkModuleDependencies`, T02.2).
- Outputs are values and codes; all text is rendered by `:ui-full` ([ADR 0004](../adr/0004-shared-level-a-ui-and-localization.md) amendment).

## Out of Scope

- TBR/TAR/GMI/AGP, alerts, and the "no glucose data" alert (EP05: T07.1, T07.3).
- Forecasts, What-if, and anything dose-related (Level F, `:forecast`).
