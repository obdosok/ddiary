# Module Spec: `:model` — Physiological Parameters

Level F KMP module, `full` only (`com.ddiary.model`). See [spec 6.1–6.6](../spec.md#61-model-goal-and-concept-level-f-full-only), [spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only), [research 0009](../research/0009-personal-insulin-action-timing.md), [research 0010](../research/0010-isf-carb-factor-iob-cob.md), [docs/architecture.md 2.2](../architecture.md#22-module-catalog-kmp-vs-android), and [spec 0009](0009-data-f.md).

## Why

- The forecast, the What-if band and the retrospective views need the user's insulin action, ISF and carbohydrate effect; these are estimated from the diary history, and each estimate must stay comparable and replaceable as methods change ([spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)).
- The first parameters are published population defaults with the user's manual values on top; personal estimators come later as experimental, versioned methods ([D291](../journal.md)–[D294](../journal.md), [D296](../journal.md)).

## Public Types & Entrypoints

- `ModelVersion(modelId, version)` (T08.20): the tag of a parameter set; `modelId` is not blank, `version` is at least 1.
- `InsulinActionCurve` (T08.21): `activity(minutesSinceDose): Double` (fraction of the total effect per minute, integral 1 over the curve) and `remaining(minutesSinceDose): Double` (fraction of the effect still to come, 1 at or before the dose, 0 at and after the end), plus `version: ModelVersion`.
- `ExponentialInsulinCurve(peakMinutes, durationMinutes, delayMinutes)` (T08.21): the curve family below; `0 < peak < duration / 2`, `delay >= 0`.
- `DefaultInsulinCurves.forCatalogId(id, category): InsulinActionCurve` (T08.21): the default curve per built-in catalog insulin, the rapid default for any other bolus insulin; a basal category is rejected.
- `InsulinOnBoard.at(timeMs, doses, curveFor): Double` (T08.21): units of bolus insulin still to act; `doses` are `BolusDose(timeMs, units, insulinId)` values, `curveFor` maps the insulin id to its curve, air shots excluded by the caller ([spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- `ParameterValue<T>(value, origin, version)` with `ParameterOrigin` `DEFAULT`, `MANUAL` (and later `PERSONAL_EXPERIMENTAL`) (T08.22).
- `CarbFactorDefaults.fromBodyWeight(kg: Double?): ParameterValue<Double>?` and `IsfDefaults.fromTotalDailyDose(doses: List<InsulinDose>, evaluationTimeMs, utcOffsetSeconds): ParameterValue<Double>?` (T08.22), in mg/dL per g and mg/dL per U; `null` is "no default". `InsulinDose(timeMs, units, isAirShot)` covers bolus and basal; a complete day is a local calendar day fully before the evaluation day.
- `ModelParameters.resolve(manual: ManualParameters, defaults: ModelParameterSet): ModelParameterSet` (T08.22): a manual value wins over every other origin and carries `ModelVersion("manual", 1)`; `ModelParameterSet(isf, carbFactor)` holds nullable values, each with its own `ModelVersion`.
- `MealCarbs(timeMs, carbsGrams, absorptionTauMinutes = null)` (T08.23): `carbsGrams` finite and not negative; `absorptionTauMinutes` finite and positive, null means the default 40 min; the caller sets the tau from the [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only) speed class.
- `CarbsOnBoard.at(timeMs, meals): Double` (T08.23): grams still to be absorbed; `CarbsOnBoard.appearanceRate(timeMs, meals): Double` (T08.23): grams per minute from the gut; plus `CarbsOnBoard.version`.

- `ModelSnapshotService(insulin, meals, catalog, profile, logger, idGenerator)` (T08.25): `snapshotAt(timeMs, utcOffsetSeconds): ModelSnapshot`, one read of the `:diary` insulin and meal range ports, the insulin catalog and the `:data-f` `ModelProfileRepository`. `ModelSnapshot(timeMs, parameters: ModelParameterSet, curveFor: (insulinId) -> InsulinActionCurve, bolusDoses, iobUnits, cobGrams)`: the inputs the `:forecast` engine and the views need ([spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)).

## Behavior & Invariants

1. **Isolation:** Level A data is read only through `:diary` ports; model state is stored only in `:data-f`. T08.21–T08.23 are pure functions over input values.
2. **Versioned parameters:** every parameter set and curve carries its `ModelVersion`; a change of a method or a constant is a new version.
3. **No advice:** the module computes descriptive parameters only; it never proposes a dose, a dose time or a "best" value.
4. **Curve family (`insulin-action-exponential`, version 1):** with peak $t_p$, duration $t_d$ and the time $t$ after the delay, $\tau = t_p (1 - t_p/t_d) / (1 - 2 t_p/t_d)$, $a = 2\tau/t_d$, $S = 1/(1 - a + (1 + a)e^{-t_d/\tau})$; activity $= (S/\tau^2)\, t\, (1 - t/t_d)\, e^{-t/\tau}$ and remaining $= 1 - S(1 - a)\big((t^2/(\tau t_d (1 - a)) - t/\tau - 1)e^{-t/\tau} + 1\big)$ for $0 \le t \le t_d$. The family is a modelling choice (`hypothesis`) parameterised by published peak and duration values ([research 0009](../research/0009-personal-insulin-action-timing.md) Recommendation 2); onset, visible end and tail are derived from it as in that note.
5. **Default curves (version 1, `research`):** duration 360 min for every bolus insulin (free-living duration of action 5–6 h, [research 0009](../research/0009-personal-insulin-action-timing.md) S12); peak 90 min for ultra-rapid insulins (`fiasp`, `lyumjev`; Fiasp clamp GIR peak about 91 min at 0.1 U/kg, research 0009 S3) and 105 min for rapid analogues (`novorapid`, `humalog`, `apidra`, and any other bolus insulin; the ultra-rapid peak scaled by the aspart/Fiasp clamp ratio 131/112, research 0009 S2); delay 0. Free-living estimates put the peak earlier (72–79 min, research 0009 S27), but with this curve family an earlier peak leaves only 16–21 % of the action after 3 h, against about 40 % in the clamp data (research 0009 S12, S7); the clamp-side peak keeps more insulin on board, which is the cautious side for the forecast ([D296](../journal.md)). With these values about 27 % (ultra-rapid) and 32 % (rapid) of the action remains at 3 h.
6. **IOB:** sum over bolus doses of `units × remaining(t − doseTime)`; a future dose contributes its full units; basal insulin is never included ([D294](../journal.md)).
7. **ISF default (version 1, `research`):** $1960/\text{TDD}$ mg/dL per U with TDD the mean daily total of logged bolus and basal insulin over the complete days of the last 7 that have logged insulin (air shots excluded); undefined (no default) below 3 such days or a TDD of 0. Walsh's 1960 is the upper end of the published 1700–1960 range, chosen because a larger ISF shows a larger insulin effect in the forecast and the What-if band, the cautious side for low glucose ([research 0010](../research/0010-isf-carb-factor-iob-cob.md), [D296](../journal.md)).
8. **$K_{\text{carb}}$ default (version 1, `research`):** $274/\text{BW}_{kg}$ mg/dL per g, the lower end of the published 274–344 range (Davidson 2008), for the same cautious reason ([D296](../journal.md)); undefined without a body weight; body weight 20–300 kg accepted.
9. **Manual priority:** a manual ISF, $K_{\text{carb}}$ or insulin timing always wins and is reported with origin `MANUAL` ([D295](../journal.md)).
10. **COB (`carb-absorption-hovorka`, version 1, `research`):** the Hovorka gut appearance $U(t) = D\, t\, e^{-t/\tau}/\tau^2$ per meal ([research 0010](../research/0010-isf-carb-factor-iob-cob.md) S1); carbs on board $= D\,(1 + t/\tau)\, e^{-t/\tau}$; bioavailability is part of $K_{\text{carb}}$, not of COB; $\tau$ defaults to 40 min when the caller gives none.

11. **Snapshot (T08.25):** bolus doses are the non-air-shot `BOLUS` records of the last 7 complete local days plus the current day and up to 24 h ahead; TDD uses all non-air-shot records (bolus and basal) of the complete days; meals are those of the last 6 h with their carbs and the default absorption time; a manual timing for an insulin replaces its default curve by `ExponentialInsulinCurve(peak, duration, 0)` (version `insulin-action-exponential` 1, origin manual, [D295](../journal.md)); body weight and manual ISF and $K_{\text{carb}}$ come from `model_profile`. A failed read is logged once without values (`model.diary_read_failed` for the insulin, meal and catalog reads, `model.profile_read_failed` for the profile and timings reads and their resolution; the record time is the evaluation time) and surfaces as `ModelSnapshotException(reason)` with `DIARY_READ_FAILED` or `PROFILE_READ_FAILED`, carrying no cause; cancellation is rethrown untouched. An insulin id missing from the catalog is treated as `BOLUS`; `curveFor` never throws; an id whose catalog category is not bolus gets the rapid default.

## Constraints

- Deterministic: the same inputs give the same values; time comes from `Clock` or from the inputs.
- No logging of glucose, doses, meals or parameter values.
- Units: internal mg/dL; display conversion stays in the UI.

## Out of Scope

- The forecast engine and What-if simulation (`:forecast`), the speed-class mapping ([spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only)), alerts, and UI.
- Personal estimators (T08.5, T08.4) and the settings UI ([UI spec 0019](ui/README.md), later).
