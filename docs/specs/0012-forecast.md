# Module Spec: `:forecast` — Glucose Forecast Engine, What-if and Predictive Low

Level F KMP module, `full` only (`com.ddiary.forecast`). See [ADR 0014](../adr/0014-forecast-engine-contract-and-band.md), [spec 6.5–6.8](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only), [research 0011](../research/0011-meal-absorption-for-the-forecast.md), [research 0012 Part B](../research/0012-glucose-alerts-and-forecast-behaviour.md), [spec 0011](0011-model.md), and [docs/architecture.md 2.2](../architecture.md#22-module-catalog-kmp-vs-android).

## Why

- One deterministic forecast serves the chart overlay, What-if, the predictive low alert, the watch feed and the backtest, so they cannot disagree ([ADR 0014](../adr/0014-forecast-engine-contract-and-band.md)).
- The engine is visual and retrospective only: it never returns a dose, a dose time or a "best" value (AGENTS.md; [spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).

## Public Types & Entrypoints

- `GlucoseForecastEngine` (T09.1): `modelId`, `modelVersion`, `forecast(context: ForecastContext): ForecastResult`.
- `ForecastContext` (T09.1): `nowMs`, `readings: List<ForecastReading(timeMs, mgDl)>` (standard-visible CGM and meter readings, oldest first), `snapshot: ModelSnapshot` (`:model`, T08.25), `meals: List<ForecastMeal(timeMs, carbsGrams, speedClass)>`, `hypotheticalDoses: List<HypotheticalDose(timeMs, units, insulinId)>` (What-if only; empty for the live forecast), `horizonMinutes` (default 240, at most 240), and `extras: Map<String, Double>` for later signals. Built by `:app-full` from the ports; the engine reads nothing else.
- `ForecastResult` (T09.1): `points: List<ForecastPoint(timeMs, mgDl, lowMgDl, highMgDl)>` at 5-minute steps from `nowMs`, `modelId`, `modelVersion`, `parameterVersions`, `health: ForecastHealth` (`OK`, `STALE` when the newest reading is older than 20 minutes, `INSUFFICIENT_DATA`), and `lowConfidenceFromMinutes: Int?`. No field for a dose, a dose time or an action.
- `MealSpeedClass` and `SpeedClassPolicy` (T09.11): `SpeedClassPolicy.classify(carbsGrams, fatGrams, proteinGrams, texture): MealSpeedClass`; `MealSpeedClass.absorptionTauMinutes` feeds `MealCarbs.absorptionTauMinutes` of `:model`.
- `BaselineForecastEngine` (T09.2): the first engine (`modelId = "baseline-physiological"`, version 1).
- `BandTable` (T09.2): versioned per-horizon error percentiles; `BandTable.population` is the fallback.
- `ForecastBacktest` (T09.12): rolling-origin replay of an engine over a list of historical contexts; reports error by horizon and by speed class, and the alert metrics of [research 0012 Part B](../research/0012-glucose-alerts-and-forecast-behaviour.md).
- `WhatIfSimulation` (T09.3): `simulate(context, units: Double, insulinId: String): ForecastResult`; accepts `0.0..10.0` and rejects anything else.
- `PredictiveLowEvaluator` (T09.4): `evaluate(result, lowBound, nowMs, state): PredictiveLowDecision` (a typed decision with the forecast value and the minutes to the crossing; no text).

## Behavior & Invariants

1. **Determinism and isolation:** equal contexts give equal results; the module reads no storage, clock, settings or network and writes nothing (ADR 0014). `Clock` is not used; time is in the context.
2. **No advice:** no public type carries a dose, a dose time, a recommended action or a "best" scenario; `WhatIfSimulation` starts from `0.0` as its only default and never searches over doses; its result is the same type as the live one.
3. **Net effect (per 5-minute step, `research`):** the glucose change per minute is `ISF × Σ units × activity(t − tDose) − K_carb × Σ appearanceRate(t − tMeal)` using `:model`'s `InsulinActionCurve` per dose (`snapshot.curveFor`) and `CarbsOnBoard.appearanceRate` with each meal's tau; a missing ISF or `K_carb` gives `INSUFFICIENT_DATA` and an empty curve, never a default invented here. Basal insulin is not a model input ([D294](../journal.md)).
4. **Meal speed classes ([spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only), [D324](../journal.md), policy `speed-class-v1`):** `FAST` (`absorptionTauMinutes = 60`, half absorbed about 100 minutes) and `SLOW` (`absorptionTauMinutes = 105`, half absorbed about 175 minutes) from the measured T1D curves of research 0011 (`research` for the half-times; the tau is their Hovorka equivalent, half-time about 1.68 tau). A meal with at least 2 fat-protein units (9 × fat g + 4 × protein g, divided by 100) is `SLOW` (`hypothesis`, to be checked by T09.12); any other meal is `FAST`; a meal without macros is `FAST`. Texture and meal duration do not change the class in policy v1; they enter only as backtested modifiers of a later policy version ([D330](../journal.md)). Amplitude is never changed by the class: carbohydrate grams × `K_carb` only.
5. **Inertia ([research 0012 Part B](../research/0012-glucose-alerts-and-forecast-behaviour.md), starting values, `hypothesis` until T09.12):** the start is the Kalman-smoothed current value with its rate (acceleration term omitted); a linear momentum over the last 15 minutes of readings is blended with weight 1 at 5 minutes falling linearly to 0 at 20 minutes; the model effects of rule 3 ramp in with weight `min((t − 5)/15, 1)`; a retrospective correction (observed minus the model's own past 30-minute forecast) fades linearly to 0 at 60 minutes. A slope change between consecutive steps is capped by a backtested limit; the default cap is unset until calibrated. The curve therefore never reverses at a sharp angle.
6. **Band:** `lowMgDl` and `highMgDl` are the central value minus and plus the 10th and 90th percentile errors of the band table at that horizon; the population table (`hypothesis`, from the 30 / 60 / 120 minute root-mean-square errors of about 20 / 32 / 46 mg/dL in research 0012 Part B, scaled to an 80 % interval and extended linearly to 240 minutes) is used until a personal table from at least 14 days of backtest exists; the band widens for `SLOW` meals and when the newest reading is above 16.7 mmol/L (300 mg/dL) ([research 0011](../research/0011-meal-absorption-for-the-forecast.md) Variability). `lowConfidenceFromMinutes` is 120.
7. **Slow-meal dip (`observation`, [D330](../journal.md), [spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)):** with a balanced `SLOW` meal and a dose at the meal, the central curve falls below its start within 40–60 minutes on the default insulin curve of [D308](../journal.md); T09.1 pins this with a synthetic test, without pinning the numbers of any insulin-curve choice as correct.
8. **Insulin caveat:** while the insulin curve origin is `DEFAULT`, the result carries it in `parameterVersions` so the UI shows that a shorter curve can miss a late low ([spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
9. **Predictive low (spec 6.7, research 0012 Part B, `hypothesis` until T09.12):** fires when the central curve reaches the low bound within 20 minutes, the current value is within 70 mg/dL above the bound, and the condition holds on two consecutive evaluations at most 10 minutes apart; after it fires the evaluator is muted for 30 minutes and mutes while a Level B low episode is shown (one fall, one alert; the predictive alert is shown instead of the low alert, never together). It is opt-in. The night gentle mode of [spec 6.7](../spec.md#67-live-analysis-and-hypoglycemia-risk-notifications-level-f-full-only) is a delivery hint (`gentle: Boolean` in the decision); posting is `:app-full`'s. Release gate: on the owner's history recall at least 80 % and at most one false alert a day.
10. **Backtest (T09.12):** rolling origin, chronological, test on the most recent days, always against the repeat-the-current-value baseline; error by horizon (30–300 minutes), by speed class and by fat-protein units; the owner's data stays outside the repo and only aggregates are reported ([research 0011](../research/0011-meal-absorption-for-the-forecast.md)).

## Constraints

- No logging of glucose, doses, meals or parameter values; failures use typed results, not exceptions with values.
- Units: internal mg/dL; display conversion stays in the UI.
- Depends only on `:model`, `:core:domain` and `:core:common`; no Android, no storage, no notification API.
- Every constant above is a named, versioned value in code, tagged with its evidence level in a comment that links this spec.

## Out of Scope

- Reading the diary and building `ForecastContext`, posting notifications, and drawing ([T11.36](../tasks/C11/T11.36-watch-server-level-f.md), [UI spec 0016](ui/README.md), `:app-full`).
- Personal estimators of ISF, `K_carb` and insulin timing (`:model`), calibration (`:calibration`).
- Texture, duration, the kcal queue and the carb sieve as engine variants until the backtest and the owner approve them.
