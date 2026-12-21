# ADR 0014: Forecast Engine Contract, Uncertainty Band and the Single-Engine Rule (`:forecast`)

## Status

Accepted (2026-12-20)

## Based on research

- [research 0011](../research/0011-meal-absorption-for-the-forecast.md) (meal timing by carbohydrate speed class)
- [research 0012](../research/0012-glucose-alerts-and-forecast-behaviour.md) Part B (inertia, band, predictive low)
- [research 0009](../research/0009-personal-insulin-action-timing.md) and [research 0010](../research/0010-isf-carb-factor-iob-cob.md) (insulin curve, ISF, COB)

## Context

- The chart overlay, the What-if slider, the predictive low alert, the watch feed's forecast line and the retrospective backtest all need a glucose forecast ([spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)–[6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)). If each builds its own, the line the user sees and the line the alert acts on can disagree, and a backtest would not test what runs.
- The model must be replaceable and comparable on the user's own history ([spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)).
- AGENTS.md forbids dose advice: a forecast tool must be unable to return a dose, a dose time or a "best" value, whatever the caller does.
- `:forecast` is `full`-only (Level F); its allowed dependencies are `:model`, `:core:domain` and `:core:common` ([architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android)).

## Decision

### 1. One engine contract, one engine instance for every consumer

- `GlucoseForecastEngine` (`modelId`, `modelVersion`, `forecast(context: ForecastContext): ForecastResult`) is the only way to obtain a forecast. The live chart line, What-if, the predictive low evaluator, the watch feed and the backtest all call the same engine instance type with the same inputs; no consumer has its own forecast math.
- `ForecastContext` is a plain value object built outside the engine: CGM readings, the `:model` snapshot (parameters with origin and version, insulin curves, bolus doses, meals), meal speed classes, optional hypothetical doses, and extensible optional signals. The engine reads no storage, clock or settings; it is deterministic for equal inputs.
- A hypothetical dose (What-if) enters only as an extra dose in the context and leaves only as a different curve and band; the slider value is not part of any stored or returned type.

### 2. The result cannot carry advice

- `ForecastResult` holds time points (`timeMs`, `mgDl` central, `lowMgDl`, `highMgDl`), metadata (`modelId`, `modelVersion`, parameter versions, horizon, a low-confidence flag from a horizon on, the insulin curve origin and the newest reading age) and a health value. There is no field for a dose, a dose time, a recommended action or a "best" scenario, and none is added without a new ADR and an owner decision.

### 3. The band is an empirical error band

- The central curve is the model forecast with inertia; the band is the per-horizon error percentiles of that engine version on the user's own rolling backtest, from a versioned table; until enough history exists a population table is used. The band is drawn as a fan without a hard edge, with a caption that it shows uncertainty, not a range of risk.
- Values: [research 0012 Part B](../research/0012-glucose-alerts-and-forecast-behaviour.md); every number stays `hypothesis` until the backtest of T09.12 passes on the owner's history.

### 4. Alerts and views depend on the result only

- The predictive low evaluator and the watch feed consume `ForecastResult`; they never call `:model` directly. `:forecast` never writes to `:core:data`, `:data-f` or any notification API; posting stays in `:app-full` ([ADR 0009](0009-background-service-and-tick.md)).

### 5. Glue stays outside the module

- Reading ports (`:diary` glucose and meals, the `:model` snapshot service) and mapping them to `ForecastContext` is `:app-full` wiring; the pure rules (speed class, inertia blend, band, backtest replay) are `:forecast`. This keeps the dependency list of [architecture 2.2](../architecture.md#22-module-catalog-kmp-vs-android) unchanged.

## Consequences

- Positive: what the user sees is what the alert and the backtest used; engines can be swapped and compared; the no-advice rule is enforced by the type, not by discipline; `:forecast` is a pure KMP module with fast JVM tests.
- Negative: every new input must go through `ForecastContext`, a versioning effort; the band needs a backtest run before its numbers are more than a hypothesis.

## Rejected Alternatives

- Separate forecast code per consumer: the chart and the alert can disagree.
- A band from a parametric Gaussian only: no source supports it for glucose at every horizon; the empirical table is checked against the user's own data.
- A What-if API that returns "the dose that reaches target": this is a bolus calculator, forbidden by AGENTS.md.
- `:forecast` depending on `:diary` to read readings itself: widens the module's boundary and makes the engine non-deterministic and harder to test.
