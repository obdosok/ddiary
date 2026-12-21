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
- `MealCarbs(timeMs, carbsGrams, absorptionTauMinutes = null, lagMinutes = 0.0)` (T08.23, T08.29): one carb part of a meal; `carbsGrams` finite and not negative; `absorptionTauMinutes` finite and positive, null means the default 40 min; `lagMinutes` finite and not negative. `MealAbsorption` (Behavior 12) sets the tau and lag.
- `MealAbsorption` (T08.29): `partsOf(timeMs, meal: MealRecord): List<MealCarbs>` and `partsOf(timeMs, components: List<MealComponent>, totals: Macronutrients): List<MealCarbs>`, the policy of Behavior 12 (`totals` are the whole meal's macros: their fat and protein set the shift, and their carbs are the one part of a meal without components); `fatProteinKcal(meal)` and `fatProteinKcal(totals)`, the whole meal's $9\,\text{fat} + 4\,\text{protein}$ kcal; with its `version` (`meal-absorption` 2). Pure, no clock or storage. `:forecast` and `:app-full` use it through their dependency on `:model`.
- `CarbsOnBoard.at(timeMs, meals): Double` (T08.23): grams still to be absorbed; `CarbsOnBoard.appearanceRate(timeMs, meals): Double` (T08.23): grams per minute from the gut; plus `CarbsOnBoard.version` (`carb-absorption-hovorka` 2 since T08.29).
- `GastricEmptying` (T08.32, Behavior 14; called by `MealTimeline` since T08.36): `inputOf(timeMs, meal: MealRecord, glucose: GlucoseAtMeal?): AbsorptionMeal`, with the grams as stored (the portion factor scales the components; source-reported carbs or no components give one component of the totals, texture and sugars unknown) and the rescue detector applied; `appearanceOf(meals, endMs, coefficients = GastricEmptyingCoefficients.PRIORS): CarbAppearance`, one deterministic simulation from the first meal's time to `endMs` in steps of at most 1 min; with its `version` (`meal-absorption` 3). Pure, no clock or storage.
- `AbsorptionMeal(timeMs, durationMinutes: Double?, components)` and `AbsorptionComponent(carbsGrams, fatGrams, proteinGrams, liquid, sugarsShare: Double?, rescue)` (T08.32): grams finite and not negative, `sugarsShare` null or 0–1, duration null or not negative (null or 0 is at once).
- `GlucoseAtMeal(mgDl, fallMgDlPerMin: Double?)` (T08.32): the detector's glucose, the fall positive while falling; `GlucoseAtMeal.of(mealTimeMs, samples: List<GlucoseSample>)` takes the newest reading within the 10 min before the meal time (never a later one) and the fall to the reading nearest 15 min before it, accepted 10–20 min earlier; null without such a reading, and then the glucose arm marks nothing.
- `GastricEmptyingCoefficients(poolKcalPerHour, liquidKcalPerHour, lagMinutes)` (T08.32): $R$, $R_L$ and $L$; `PRIORS` are 120, 180 and 30 (T08.35 adds the manual override and its origin).
- `CarbAppearance` (T08.32): `rateAt(timeMs)` in g/min, `onBoardAt(timeMs)` in g (carbs in the stomach, in the gut or not yet eaten, so a later meal counts in full), and `halfAbsorbedAtMs: List<Long?>` per input meal (null without carbs or not reached by the end); outside the simulated span the rate is 0 and the carbs on board keep the value at the nearer end.
- `MealTimeline.of(meals: List<TimedMeal(timeMs, meal: MealRecord)>, glucose: List<GlucosePoint(timeMs, mgDl)>, endMs): MealTimeline(appearance: CarbAppearance, timings: List<MealTiming(timeMs, fatProteinKcal, halfAbsorbedAtMs: Long?)>)` (T08.36): the snapshot service's and the backtest CLI's one way to a `CarbAppearance`; meals are sorted by time, a meal without carbs is no input, and `GlucoseAtMeal.of` gives each meal's detector glucose from `glucose` (no `IMPLAUSIBLE` readings; the caller drops them).

- `ModelSnapshotService(insulin, meals, glucoseBetween, profile, logger, idGenerator)` (T08.25, T08.27; T08.36 added `glucoseBetween`, the `:diary` glucose range read `(fromUtcEpochMs, toUtcEpochMs) -> Flow<List<GlucoseReading>>`): `snapshotAt(timeMs, utcOffsetSeconds): ModelSnapshot`, one read of the `:diary` insulin, meal and glucose range reads and the `:data-f` `ModelProfileRepository`; the meals become one `CarbAppearance` (`MealTimeline`, below), so the Home COB and the forecast use one value. `ModelSnapshot(timeMs, parameters: ModelParameterSet, curveFor: (insulinId) -> InsulinActionCurve, bolusDoses, iobUnits, cobGrams, carbAppearance: CarbAppearance = CarbAppearance.NONE, mealTimings: List<MealTiming> = emptyList(), defaults: ModelParameterSet = ModelParameterSet(null, null))`: the inputs the `:forecast` engine and the views need ([spec 6.8](../spec.md#68-architectural-extensibility-of-the-forecast-model-level-f-full-only)); `carbAppearance` is the one carb appearance of the meals and `cobGrams` its carbs on board at `timeMs`; `defaults` are the default ISF and $K_{\text{carb}}$ before manual priority (T10.61, the "Default now" line of [UI spec 0019](ui/0019-model-parameters.md)).

## Behavior & Invariants

1. **Isolation:** Level A data is read only through `:diary` ports; model state is stored only in `:data-f`. T08.21–T08.23 are pure functions over input values.
2. **Versioned parameters:** every parameter set and curve carries its `ModelVersion`; a change of a method or a constant is a new version.
3. **No advice:** the module computes descriptive parameters only; it never proposes a dose, a dose time or a "best" value.
4. **Curve family (`insulin-action-exponential`, version 1):** with peak $t_p$, duration $t_d$ and the time $t$ after the delay, $\tau = t_p (1 - t_p/t_d) / (1 - 2 t_p/t_d)$, $a = 2\tau/t_d$, $S = 1/(1 - a + (1 + a)e^{-t_d/\tau})$; activity $= (S/\tau^2)\, t\, (1 - t/t_d)\, e^{-t/\tau}$ and remaining $= 1 - S(1 - a)\big((t^2/(\tau t_d (1 - a)) - t/\tau - 1)e^{-t/\tau} + 1\big)$ for $0 \le t \le t_d$. The family is a modelling choice (`hypothesis`) parameterised by published peak and duration values ([research 0009](../research/0009-personal-insulin-action-timing.md) Recommendation 2); onset, visible end and tail are derived from it as in that note.
5. **Default curves (version 2, owner's choice, [D308](../journal.md)):** duration 300 min for every bolus insulin (the short end of the published free-living 5–6 h, [research 0009](../research/0009-personal-insulin-action-timing.md) S12; Fiasp about 5 h at 0.1 U/kg, S3); peak 55 min for ultra-rapid insulins (`fiasp`, `lyumjev`) and 75 min for rapid analogues (`novorapid`, `humalog`, `apidra`, and any other bolus insulin), the OpenAPS/Loop practice peaks (research 0009 S32, S33); delay 0. With these values about 18 % / 12 % of the action is done at 40 min and 9 % / 16 % remains at 3 h (ultra-rapid / rapid). Caveat: clamps put 31–43 % of the action after 4 h (research 0009 S7, S12), so this curve can miss a late low; it is shown with IOB and the forecast until a backtested personal curve replaces it. Version 1 (360 min, peaks 90 / 105 min, [D296](../journal.md)) is superseded.
6. **IOB:** sum over bolus doses of `units × remaining(t − doseTime)`; a future dose contributes its full units; basal insulin is never included ([D294](../journal.md)).
7. **ISF default (version 1, `research`):** $1960/\text{TDD}$ mg/dL per U with TDD the mean daily total of logged bolus and basal insulin over the complete days of the last 7 that have logged insulin (air shots excluded); undefined (no default) below 3 such days or a TDD of 0. Walsh's 1960 is the upper end of the published 1700–1960 range, chosen because a larger ISF shows a larger insulin effect in the forecast and the What-if band, the cautious side for low glucose ([research 0010](../research/0010-isf-carb-factor-iob-cob.md), [D296](../journal.md)).
8. **$K_{\text{carb}}$ default (version 1, `research`):** $274/\text{BW}_{kg}$ mg/dL per g, the lower end of the published 274–344 range (Davidson 2008), for the same cautious reason ([D296](../journal.md)); undefined without a body weight; body weight 20–300 kg accepted.
9. **Manual priority:** a manual ISF, $K_{\text{carb}}$ or insulin timing always wins and is reported with origin `MANUAL` ([D295](../journal.md)).
10. **COB (`carb-absorption-hovorka`, version 1, `research`):** the Hovorka gut appearance $U(t) = D\, t\, e^{-t/\tau}/\tau^2$ per meal ([research 0010](../research/0010-isf-carb-factor-iob-cob.md) S1); carbs on board $= D\,(1 + t/\tau)\, e^{-t/\tau}$; bioavailability is part of $K_{\text{carb}}$, not of COB; $\tau$ defaults to 40 min when the caller gives none. Version 2 (T08.29): per part, with $t$ counted from the meal time plus the part's lag ($U = 0$ and the full $D$ on board during the lag); a part with lag 0 gives exactly version 1.

11. **Snapshot (T08.25):** bolus doses are the non-air-shot `BOLUS` records of the last 7 complete local days plus the current day and up to 24 h ahead; TDD uses all non-air-shot records (bolus and basal) of the complete days; meals are those of the last 8 h (T08.36; a cluster that began before a shorter window would lose its earlier pool kcal and come out faster, [D405](../journal.md)), all simulated once by `GastricEmptying` of Behavior 14 into the snapshot's `carbAppearance` (T08.36): `CarbAppearance` from the first meal to the evaluation time plus 240 min, the forecast's longest horizon; `mealTimings` carries per meal with carbs (a meal without carbs has no timing, but its fat and protein are in the simulation; a meal with no carbs, fat or protein is dropped) its time, its fat-protein kcal ($9\,\text{fat} + 4\,\text{protein}$) and `halfAbsorbedAtMs`; `cobGrams` is `carbAppearance.onBoardAt(timeMs)`, so the Home COB and the forecast read the same value; glucose is read through the `:diary` glucose range read, which includes manual (fingerstick) readings, over the same window plus 25 min before its start (so the first meal's fall window is covered): `IMPLAUSIBLE` readings are dropped, every other status is kept (`LO` counts as low), each kept reading becomes a `GlucoseSample` and `GlucoseAtMeal.of` gives the rescue detector's glucose at each meal; a manual timing for an insulin replaces its default curve by `ExponentialInsulinCurve(peak, duration, 0)` (version `insulin-action-exponential` 1, origin manual, [D295](../journal.md)); a manual timing equal to the default curve's peak and duration counts as the default origin wherever an origin is shown, until the snapshot carries the origin itself (T10.62 Home IOB, T09.15 forecast basis); body weight and manual ISF and $K_{\text{carb}}$ come from `model_profile`; `defaults` carries the default ISF and $K_{\text{carb}}$ whatever the manual values are (null without the TDD days or the body weight). A failed read is logged once without values (`model.diary_read_failed` for the insulin, meal and glucose reads, `model.profile_read_failed` for the profile and timings reads and their resolution; the record time is the evaluation time) and surfaces as `ModelSnapshotException(reason)` with `DIARY_READ_FAILED` or `PROFILE_READ_FAILED`, carrying no cause; cancellation is rethrown untouched. The insulin catalog is not read: a dose is bolus by its record category, and `curveFor` never throws, giving the ultra-rapid or rapid default by insulin id.

12. **Meal absorption, current (`meal-absorption-v2`, T08.29; superseded by Behavior 14 when T08.32 lands, deleted by T08.33; [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only); owner, [D397](../journal.md), [D400](../journal.md), [D401](../journal.md)):** each meal component with carbs is one part: its carb grams, $\tau = (T_g + (1 - s) D_g) \cdot S$ and a lag $L$.
    - **Gastric stage, by texture:**

      | Texture | $T_g$ | Lag $L$ |
      | :--- | :--- | :--- |
      | `LIQUID` | 15 min | 3 min |
      | `SOFT` | 25 min | 10 min |
      | `SOLID` | 20 min | 30 min |

    - **Digestion stage, by the sugars share $s$ of carbs (0–1):** $D_g$ = 25 min for carbs that still need digestion.
    - **Shared stomach:** $S = 1 + 1.5\, f / (f + 200)$, with $f$ the whole meal's fat and protein kcal ($9\,\text{fat} + 4\,\text{protein}$). $S(0) = 1$, $S$ grows smoothly and saturates at 2.5.
    - **Unknown texture:** the part uses $\tau = 60 \cdot S$ and $L = 0$, whatever its sugars share. With no fat or protein that is exactly the former FAST (tau 60, no lag). At $f = 200$ kcal, the former SLOW threshold, it gives the former SLOW half-absorbed time (about 176 min), so the old step becomes a slope through both of its points.
    - **Unknown sugars share with a known texture:** $s = 0$, so no free-sugar speed-up is applied.
    - **A meal without components** is one part with unknown texture, using the meal's carbs, fat and protein. A meal with source-reported carbs is treated the same way, because its reported grams win over its components (`MealRecord.carbsGrams`); the portion factor scales the components' grams and the fat and protein.
    - **Amplitude:** carbohydrate grams only.
    - **Evidence:** the direction of each stage is `research` (liquids empty with about 3 min lag and solids with 30–60 min, research 0011 [14][15]; free sugars need no digestion). Every number above is `hypothesis`, set to meet both measured T1D anchors of research 0011 [4] (a high-glycaemic-load meal half absorbed at about 100 min, a low-glycaemic-load meal with more fat and protein at about 175 min) and a dextrose drink in about half an hour. Half-absorbed times (Hovorka half point $1.678\,\tau$, plus the lag). Each row's inputs are exact: they are the test inputs of T08.29, chosen to illustrate, not measured values of those foods ($s$ the sugars share, $f$ the whole meal's fat and protein kcal):

      | Meal | Inputs | Half absorbed | Anchor or former rule |
      | :--- | :--- | :--- | :--- |
      | Dextrose tablet | `LIQUID`, $s = 1$, $f = 0$ | 28 min | about 30 min |
      | Beer | `LIQUID`, $s = 0.05$, $f = 0$ | 68 min | — |
      | Date | `SOFT`, $s = 0.95$, $f = 10$ | 57 min | — |
      | Cooked buckwheat, carbs only | `SOFT`, $s = 0$, $f = 0$ | 94 min | — |
      | Cooked buckwheat with its own protein | `SOFT`, $s = 0$, $f = 40$ | 115 min | — |
      | Solid starch, no fat | `SOLID`, $s = 0$, $f = 0$ | 106 min | about 100 min [4]; former FAST 101 |
      | Buckwheat with cutlets | `SOFT`, $s = 0$, $f = 345$ | 174 min | about 175 min [4]; former SLOW 176 |
      | Unknown texture | $f = 0$ / $200$ / $345$ | 101 / 176 / 196 min | former FAST 101, SLOW 176 / 176 |

      Ceilings at saturation: `SOFT` and `SOLID` about 220 min, unknown texture about 250 min. Known deviation: an unknown-texture meal with $f$ above 200 kcal is up to about 20 min slower than the former SLOW at $f = 345$; slower is the side that still shows an early dip after an immediate bolus ([D330](../journal.md)), and the T09.1 backtest settles both anchors.
    - **Which way to err ([D405](../journal.md)):** when a lag or a stage time is uncertain, err longer, never shorter. After an immediate bolus a later carb appearance draws a deeper early dip ([D330](../journal.md)), so overstating the delay shows that risk and understating it hides it. Two values sit on the short side of this rule:
      - unknown-texture lag 0, kept so the fallback reproduces the former FAST ([D397](../journal.md));
      - `LIQUID` lag 3 (gastric emptying, research 0011 [14][15]), while the owner's history shows a note-to-rise onset of 17–32 min for liquids on a different scale (research 0011).
      - Neither changes before T08.31 puts both on one scale and the owner decides.
    - **Provisional, superseded by Behavior 14 (owner, [D406](../journal.md)):** this rule has no amount term. 20 g and 100 g of the same food get the same $\tau$, so 20 g of buckwheat is half absorbed at about 101 min, while a stomach emptying about 120 kcal/h passes its ~92 kcal in about 46 min. Carbohydrate calories slow nothing here, while fat and protein calories do through $S$. The slow anchor (buckwheat with cutlets, 745 kcal, about 6 h at 120 kcal/h) is reproduced by meal size alone, so $S$ is most likely a stand-in for the missing amount term. The numbers above are provisional, not settled by the anchors.
    - **Known limits:**
      - this rule sits at carb sieving 0: a meal's fat stretches all of its carbs, and none jumps the queue;
      - it does not read the logged `MealDuration`.
      - On the owner's multi-dish meals sieving 0 left 67 % of meals still delivering carbs after the excursion was over (research 0011). T08.31 measures this on ddiary's data and T08.32 tests the queue variant.
    - **Out of scope:** the shared gastric queue for meals in sequence ([D398](../journal.md)) and alcohol ([D399](../journal.md)).

13. **Joint personal ISF and $K_{\text{carb}}$ (`joint-fit-huber`, version 1, T08.28, [spec 6.3](../spec.md#63-carbohydrate-impact-factor-effect-of-1-g-of-carbs-on-blood-glucose-level-f-full-only), [spec 6.4](../spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only); [D314](../journal.md), [D402](../journal.md); every threshold below is `hypothesis`):**
    - **Window:** a start time $t_0$ and an end $t_1 = t_0 + W$, with $W$ 4 or 5 h. Per window:
      - $\Delta G = G(t_1) - G(t_0)$, each end the median reading within ±10 min;
      - $C$ = grams absorbed between $t_0$ and $t_1$ from every logged meal, earlier ones included, by the COB of Behaviors 10 and 12;
      - $A$ = units of action delivered between $t_0$ and $t_1$ from every non-air-shot bolus, earlier ones included, by the resolved curves.
      - Earlier meals and doses are modelled, never a reason to exclude.
    - **Three kinds**, all fitted together:
      - **correction:** starts at a bolus of at least 0.5 U, with $C$ below 2 g; it pins ISF;
      - **uncovered meal:** starts at a meal of at least 10 g carbs with no bolus from 30 min before to 60 min after; it pins $K_{\text{carb}}$;
      - **covered meal:** any other meal start; it carries the ratio.
      - Fitting only covered meals makes $C$ and $A$ collinear, because doses follow carbs.
    - **Length:** the report gives N per kind for both 4 and 5 h. The default is the length with more windows of the scarcer pinning kind; it is recorded in research 0010.
    - **Exclusions:**
      - CGM coverage below 0.8 over the window or the hour before;
      - glucose range above 15 mg/dL over the 30 min before $t_0$;
      - a suspected unlogged hypo treatment: below 70 mg/dL, then a rise of at least 36 mg/dL within 2 h without logged carbs;
      - a logged hypo treatment: any window containing a rescue carb (the T08.32 rule) or carbs logged while glucose was below 70 mg/dL (the level 1 hypoglycaemia threshold, `research`, [research 0012](../research/0012-glucose-alerts-and-forecast-behaviour.md) [1]). During a low the liver raises glucose on its own, and crediting that rise to the carbs would inflate $K_{\text{carb}}$ for all food ([D407](../journal.md)). This is the same class of exclusion as the carb-signature check below;
      - the dirty-day rules of [spec 10.4](../spec.md#10-open-questions-for-the-next-iteration) and research 0010 Recommendation 3 (exercise, illness, long time above the renal threshold).
    - **Absence of a food log is not absence of food:**
      - a correction window counts only when the trace shows no carb signature: glucose never more than 18 mg/dL (1.0 mmol/L) above the start value held with its pre-start trend;
      - a window that fails this check is excluded, never fitted as $C = 0$;
      - so an unlogged snack can never become a personal parameter.
    - **Fit:** Huber regression ($k = 1.345$ times a MAD-based scale) of $\Delta G = K \cdot C - \text{ISF} \cdot A + d$:
      - the intercept $d$ is basal minus endogenous output over the window;
      - $K$ and ISF are constrained positive;
      - the fit is deterministic, with a fixed-seed bootstrap of 1000 window resamples.
    - **Verdict:** `NOT_IDENTIFIABLE` by default.
      - A parameter is *determined* when its pinning kind has at least 10 windows and its bootstrap 95 % interval is at most ±25 % of the estimate. ISF is pinned by corrections and $K$ by uncovered meals.
      - The verdict is `IDENTIFIABLE`, `ISF_ONLY` or `K_ONLY` accordingly.
      - The output names the weakly determined parameter and why: too few windows of its kind, or a wide interval. It never gives a weak parameter a confidence-looking interval.
    - **Output:** `PersonalFit(verdict, isf: ParameterValue<Double>?, carbFactor: ParameterValue<Double>?, countsByKind, excludedByRule, correlationCA, perWindowK)`.
      - A determined value has origin `PERSONAL_EXPERIMENTAL` and `ModelVersion("joint-fit-huber", 1)`; a weak one is null.
      - `perWindowK` is $(\Delta G + \text{ISF}_{\text{resolved}} A - d)/C$ per meal window: a diagnostic (median, quartiles), never the estimate.
      - The fit never replaces the default or the manual value; no UI in T08.28 (display in a later C10 task).

14. **Meal absorption, target model (`meal-absorption` version 3, T08.32; implemented as `GastricEmptying`, wired by T08.36; owner, [D406](../journal.md), [D407](../journal.md), [D437](../journal.md)–[D439](../journal.md)):** carbohydrate appearance is metered by gastric emptying, and the amount eaten decides the time. It replaces Behavior 12 when T08.36 wires it, and T08.33 deletes Behavior 12's code. Every number used here appears in the coefficient table below with all of its columns filled, or it is not part of the model.
    - **Inputs (owner):**
      - **Per component:** carbs, fat and protein in g; texture (`LIQUID`, `SOFT`, `SOLID` or unknown); sugars in g, with $s$ = sugars ÷ carbs.
      - **Source:** each value comes from the first source that has it: the label, then the food library, then the meal AI.
      - **Unknowns:** an unknown texture counts as not liquid, and unknown sugars as 0. A component without carbs gives no part.
      - **Also needed:** the meal time, and glucose with its rate at the meal time for the rescue detector.
      - **The meal AI returns only table facts:** macros, sugars and the texture enum. Never a speed, a glycaemic index, a starch type or a fast/slow class. This is the owner's rule, so the model has nothing the LLM could invent.
    - **Dissolved fraction $\delta$, by texture and sugars share (owner):** a `LIQUID` component has $\delta = 1$. Every other component, and one of unknown texture, has $\delta = \delta_o + (1 - \delta_o) \cdot \text{clamp}((s - s_{lo}) / (s_{hi} - s_{lo}), 0, 1)$ with $s_{lo} = 0.2$ and $s_{hi} = 0.8$. So $s \le 0.2$ gives $\delta_o$, $s \ge 0.8$ gives 1, and it is linear between. An unknown $s$ counts as 0, so $\delta_o$.
      - Cooked starch is hydrated and travels in the chyme, so it counts as dissolved without being sugar. Its remaining step is digestion, which the gut stage charges.
      - **Why the ramp:** sugar dissolves in the stomach whatever the food looks like. Without it, dextrose tablets outside a low were half absorbed at 37 min and dates at 45. Ice cream eaten 45 min after buckwheat with a cutlet queued behind the meal in the solid pool.
      - **No double charge for starch:** the ramp's floor is $\delta_o$, so starchy food (white bread, mash with a cutlet) is unchanged and still pays only in the gut stage. This is why the earlier $\delta = s$ was removed, and the ramp does not bring it back.
      - **A ramp, not a step at 0.8:** there is no cliff between 79 % and 81 % sugars.
      - **Not the glycaemic index:** it mixes height with speed, fructose has a low index though it is fast, and the meal AI would have to invent it for mixed dishes.
      - **Fat does not slow the dissolved part:** 50 g of milk chocolate (s 0.9, 15 g fat) reaches half at about 30 min, as fast as ice cream. This matches the owner's sensor experience: chocolate melts in the mouth and raises his glucose like ice cream does (`observation`, one person).
      - **The solid lag stays constant:** sugars already act in two places, the ramp and the gut stage. A third would count the same property again.
      - `SOFT` and `SOLID` are captured (T05.20) but deliberately not distinguished: no measured anchor separates them, and a third value moved no test meal by more than 12 min. No check on the owner's data is planned (T08.34 is dropped by the owner). Do not make the model read the difference, and do not drop the capture as unused.
    - **Liquid phase:** the dissolved carbs of a cluster leave together at $R_L$ kcal/h of their carbohydrate energy, with no lag.
    - **Solid pool:** the remaining carbs plus all of the cluster's fat and protein form one pool, which empties at $R$ kcal/h after a lag $L$. Carbs leave in proportion to the pool's kcal.
      - **Lag per cluster:** $L$ is counted from the cluster's first inflow and does not restart when a meal joins; a new cluster starts a fresh lag (`hypothesis`; the owner judged it plausible, "the stomach is already working").
      - **Mixed, not first in, first out:** a joining meal's carbs start leaving at once, in proportion to the pool's kcal.
      - **Joining does not delay a dissolved item:** ice cream eaten 45 min after buckwheat with a cutlet is fully dissolved by the ramp and goes through the liquid phase, empty by then, so it comes out 6 / 25 / 46 min from when it is eaten, the same as alone.
    - **Fat** acts only through its kcal in the pool. There is no fat rate brake ([D438](../journal.md), `observation`): on the owner's 115 isolated meals, timing did not respond to fat between fat shares 0.29 and 0.63, where 102 of them sit. Only 6 sit below 0.29 and none below 0.20, so the data excludes a large brake but cannot separate a small one from none.
    - **Gut stage:** carbs leaving the stomach appear through a first-order delay with mean $T_A + (1 - s)\, D_G$, where $s$ is the component's sugars share. An unknown $s$ counts as 0, so the meal comes out slower, never faster ([D405](../journal.md)).
    - **Amplitude:** carbohydrate grams only.
    - **Clusters:** a meal joins the open cluster while that cluster's stomach is not empty (pool or liquid phase still holding anything); otherwise it opens a new one. A meal with a logged `MealDuration` flows in evenly over it. A cluster is an assignment, not a window.
      - **No time gap:** both phases empty linearly, so "empty" is reached at a finite time and needs no threshold. A fixed gap (the earlier app closed a cluster after 120 min) would declare a fresh stomach while the previous meal is still in it: at the priors a 767 kcal pool has emptied under half of itself by 120 min. That would be worst on exactly the fatty dinners the cluster exists for, so the remaining-contents test is the whole rule.
      - **Expected, not a bug:** a fatty meal joining a cluster adds kcal to the pool, so carbs still waiting from the earlier meal arrive later.
    - **Rescue, the limit of the formula (D407):** carbs that the detector marks take $\delta = 1$ and $s = 1$, open their own cluster and never queue behind a meal. The detector marks:
      - a `LIQUID` component with $s \ge 0.8$ (`hypothesis`);
      - with texture or $s$ unknown, carbs logged below 70 mg/dL (level 1 hypoglycaemia, `research`, [research 0012](../research/0012-glucose-alerts-and-forecast-behaviour.md) [1]) or while glucose falls faster than 2 mg/dL/min over 15 min (`hypothesis`).
      - Bread eaten during a low is then treated as fast liquid sugar. That is physiologically false on purpose and lasts only while the low does. A forecast that misses a low being treated is wrong at the moment it matters most, so we do not take the pessimistic error. Do not "fix" it into correctness.
      - The thresholds are fixed in code and never user-editable, at any tier ([D439](../journal.md)).
    - **Learning excludes hypo episodes:** a rescue part and carbs logged during a low never enter any fit (Behavior 13).
    - **Coefficients.** Each records the range it was measured over. A use outside that range is named where it is used, in the spec text or in a code comment linking here. All values are priors. No fit on the owner's data is planned: the owner dropped the backtest (T08.34) on 2026-12-21 and judges plausibility himself on everyday meals. If he asks for a fit, it is pooled over all of his meals, and a coefficient that does not earn a visible improvement across the whole history is not added (owner).

      **What rests on what.**
      - **Research:** the structure. Liquids empty ahead of solids and do not wait for them; solids empty near-linearly after an initial lag; emptying is limited by calories; and the 70 mg/dL low threshold.
      - **The owner (`observation`, one person):** there is no fat brake, from his 115 meals, and chocolate behaves like ice cream.
      - **`hypothesis`:** almost every number. That is $\delta_o$, the sugars ramp, $R$, the size of $R_L$, $L$, $T_A$, $D_G$, the cluster rule, the lag that does not restart, liquids not slowed by a full stomach, and the rescue thresholds other than 70 mg/dL.
      - The table below holds the details.

      | Symbol | Meaning | Value | Source | Evidence | Range measured over | Quantity measured | Status |
      | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
      | $\delta_o$ | dissolved fraction, not liquid or unknown, at $s \le 0.2$ | 0.35 (0.3–0.4) | fit to the six points of [4], with the other values as below | `hypothesis` | two 121 g carbohydrate soft mixed meals; their fat and protein assumed (60–150 and 300–400 kcal; abstract only) | plasma glucose appearance (tracer) | prior; no fit planned |
      | $s_{lo}$, $s_{hi}$ | sugars-share ramp of $\delta$, from $\delta_o$ to 1 | 0.2; 0.8 | owner's plausibility check on everyday meals | `hypothesis` | not measured | — | prior; no fit planned |
      | $R_L$ | liquid phase rate | 180 kcal/h | early phase of liquid glucose emptying, 3.2 kcal/min dilute [12][13]; jointly with [4] and the dextrose case | direction `research`, size `hypothesis` | liquid glucose loads; one 15 g dextrose case | gastric emptying (aspiration, scintigraphy) | prior; no fit planned |
      | $R$ | solid pool rate | 120 kcal/h | steady liquid glucose emptying, 2–3 kcal/min [12][13]; one 300 kcal mixed meal [16] | linear shape `research` [15]; value for solid mixed meals `hypothesis` | liquid glucose in its steady phase; one 300 kcal meal | gastric emptying (solid scintigraphic marker for [16]) | prior; no fit planned |
      | $L$ | solid lag | 30 min | lag phase of solid emptying, 30–60 min [15] | `research` | radiolabelled solid meals | gastric emptying (scintigraphy), not plasma appearance. **Our only fit against plasma appearance disagrees:** with the lag free, [4] put it near 0 (research 0011) | prior; no fit planned |
      | $T_A$ | gut floor | 10 min | set so 15 g dextrose is half absorbed at 15–20 min | `hypothesis` | glucose tablets only | clinical onset of glucose tablets | prior; no fit planned |
      | $D_G$ | extra digestion time for non-sugar carbs | 25 min | carried from Behavior 12 | `hypothesis` | not measured | — | prior; no fit planned |
      | cluster | join while the stomach is not empty | no constant | follows from the pool itself; the earlier app's 120 min gap is rejected (see Clusters) | `hypothesis` | not measured | — | rule; no check planned |
      | rescue thresholds | sugars share, low, fall rate | 0.8; 70 mg/dL; 2 mg/dL/min over 15 min | D407; level 1 hypoglycaemia (research 0012 [1]) | 70 mg/dL `research`, the others `hypothesis` | — | — | fixed safety boundary, never fitted or user-editable |

    - **Test cases** (half absorbed at the priors, with no fat brake; the inputs are the T08.32 test inputs, chosen to illustrate, not measured values):

      | Meal | Texture known | Texture unknown |
      | :--- | :--- | :--- |
      | Dextrose 15 g (rescue) | 18 min | 18 min (detector) |
      | Dextrose 6 g, outside a low | 11 min | 11 min |
      | Beer 0.5 l (18 g carbs, $s$ 0.3) | 32 min | 50 min |
      | Buckwheat, 20 g carbs | 64 min | 64 min |
      | Buckwheat, 62 g carbs | 93 min | 93 min |
      | Buckwheat with cutlets (62 g carbs, 767 kcal) | 146 min | 146 min |
      | Pancakes with butter (60 g carbs) | 110 min | 110 min |
      | Ice cream 100 g ($s$ 0.9) | 25 min | 25 min |
      | Ice cream 45 min after buckwheat with a cutlet (cluster) | — | ice cream itself 25 min from when it is eaten, the same as alone; the whole meal 81 min from the first bite of buckwheat |
      | Milk chocolate 50 g ($s$ 0.9, 15 g fat) | — | 30 min |
      | [4] fast meal, 121 g (measured 100 min) | — | 120 min |
      | [4] slower meal, 121 g (measured 175 min) | — | 147 min |

      Knowing the texture never makes a meal slower. The fit to the six [4] points has an RMS of about 23 min. That is worse than Behavior 12, which reached the slow anchor through a multiplier tuned to that very meal, so its fit was circular.
    - **Sequences** (the later item's 5 % / 50 % / 90 % absorbed, counted from when it was eaten, against the same item eaten alone; same script and priors as above):

      | Sequence | Later item in the sequence | Same item alone |
      | :--- | :--- | :--- |
      | Cream soup, then buckwheat 200 g at +15 min | 15 / 86 / 172 min | 14 / 79 / 142 min |
      | Buckwheat, then a bun at +30 min | 11 / 71 / 157 min | 12 / 74 / 130 min |
      | Buckwheat with a cutlet, then beer 0.5 l at +60 min | 8 / 32 / 76 min | 8 / 32 / 76 min |
      | Buckwheat 200 g with a cutlet, then ice cream 100 g at +45 min | 6 / 25 / 46 min | 6 / 25 / 46 min |

      In the second sequence the buckwheat itself is half absorbed at 100 min instead of 79, because the bun's kcal join its pool. Single foods for the "not modelled" list below: cake 80 g (40 g carbs, $s$ 0.55, 16 g fat) at 12 / 46 / 119 min, a white bun at 13 / 76 / 135 min and spaghetti at 14 / 78 / 139 min.
    - **Long meals** (5 % / 50 % / 90 % absorbed, from when eaten): the owner observes that these raise his glucose for 3 h or more, and the model agrees through the pool's kcal alone (`observation`, one person).

      | Meal | Absorbed |
      | :--- | :--- |
      | Pizza 300 g (770 kcal) | 22 / 142 / 336 min |
      | Pancakes with cheese and ham | 18 / 128 / 293 min |
      | Spaghetti bolognese 350 g | 20 / 124 / 272 min |

    - **Inputs of the cases** (carbs, fat and protein in g; texture; sugars share $s$). They are the dictionary `F` of the case script, so the script and this table are one source. In the "Texture unknown" column the texture is unknown and the sugars share is as stated.

      | Item | Carbs | Fat | Protein | Texture | $s$ |
      | :--- | :--- | :--- | :--- | :--- | :--- |
      | Dextrose 6 g | 6 | 0 | 0 | not liquid | 1.0 |
      | Beer 0.5 l | 18 | 0 | 2 | liquid (or unknown) | 0.3 |
      | Ice cream 100 g | 22 | 11 | 4 | not liquid (or liquid) | 0.9 |
      | Milk chocolate 50 g | 28 | 15 | 4 | not liquid | 0.9 |
      | Cream soup 300 ml | 12 | 12 | 5 | liquid | 0.3 |
      | Cake 80 g | 40 | 16 | 5 | not liquid | 0.55 |
      | White bun | 35 | 3 | 6 | not liquid | 0.10 |
      | Spaghetti 130 g | 40 | 1.5 | 7 | not liquid | 0.03 |
      | Buckwheat 200 g | 40 | 2 | 8 | not liquid | 0.02 |
      | Cutlet 100 g | 8 | 15 | 15 | not liquid | 0 |
      | Bun 60 g (second sequence) | 30 | 5 | 5 | not liquid | 0.2 |
      | Buckwheat with a cutlet (third sequence) | 48 | 17 | 23 | not liquid | 0.02 |
      | Dextrose 15 g, rescue | 15 | 0 | 0 | rescue ($\delta = 1$, $s = 1$) | 1.0 |
      | Buckwheat, 20 g carbs | 20 | 1 | 4 | not liquid | 0.02 |
      | Buckwheat, 62 g carbs | 62 | 3 | 12 | not liquid | 0.02 |
      | Buckwheat with cutlets, 767 kcal | 62 | 39 | 42 | not liquid | 0.02 |
      | Pancakes with butter | 60 | 20 | 12 | not liquid | 0.1 |
      | [4] fast meal | 121 | 5 | 15 | unknown | unknown (0) |
      | [4] slower meal | 121 | 22 | 38 | unknown | unknown (0) |
      | Pizza 300 g | 90 | 30 | 35 | not liquid | 0.05 |
      | Pancakes with cheese and ham | 60 | 30 | 30 | not liquid | 0.1 |
      | Spaghetti bolognese 350 g | 75 | 20 | 30 | not liquid | 0.08 |

      The [4] carbohydrate is the paper's 121 g. Their fat and protein are **assumptions** within the ranges named in the $\delta_o$ row (about 105 and 350 kcal), because only the abstract was available.

    - **Deliberately not modelled:**
      - **Starch type:** a white bun and spaghetti come out the same, half at about 76 and 78 min. One flag cannot separate even those two: the flour is the same, but dense pasta digests slowly. A cake differs only through its sugars, half at 46 min at $s$ 0.55. The owner's rule is to stop at a simple model that the LLM cannot fantasise into.
      - **Fibre.**
      - **A full stomach slowing liquids:** beer 60 min after a dinner comes out as fast as beer alone, half at 32 min, because the liquid phase is usually empty by then. This is an untested assumption (`hypothesis`); the owner has not confirmed it from his sensor.
    - **Known limits:**
      - the two [4] meals come out about 27 min apart against the measured 75, because nothing we log separates them beyond their fat and protein kcal;
      - **$R$ most likely rises with meal size.** This is one limit seen from both ends, and its direction is clear: the small meal empties too fast and the large one too slow.
        - **Small:** a 300 kcal mixed meal is about 81 % emptied at 2 h, against the measured 40–76 % [16].
        - **Large:** a 767 kcal fatty dinner is about 44 % absorbed by 2 h, below what the owner's sensor curves show.
        - **Caveats:** [16] tracks a solid marker, so it is not like for like. [4]'s tracer meal of similar size had about 35 % by 2 h, so the large-meal side is the weaker of the two.
        - **The leading hypothesis** is a size-dependent $R$ (Hunt, research 0011 [11]). It is not added now ([D437](../journal.md)). It would be the first question for a fit on the owner's data, if he asks for one.
      - **Small meals are timed by the fixed delays, not by the kcal queue:**
        - buckwheat 20 g comes out at 10 / 64 / 120 min, though its pool of about 75 kcal empties in about 40 min;
        - with $L$ = 0 it would be 8 / 40 / 95 min, and with a flat 10 min gut stage 6 / 47 / 73 min;
        - both delays are `hypothesis`, and $L$'s row already records that our only fit put it near 0;
        - if the owner sees small portions finish clearly before 2 h, one of the two is too long. $L$ is on his parameters screen; $D_G$ is a food property and is not.
      - at 4 h the 300 kcal meal is about 100 % emptied, against 84–98 % [16];
      - suspected gastroparesis would lower $R$ and $R_L$ for him personally;
      - alcohol is not modelled ([D399](../journal.md)).
    - **Personal values:** $R$, $R_L$ and $L$ may be set manually on the model parameters screen, where manual wins (Behavior 9). Food properties ($\delta_o$, $D_G$, $T_A$) and the rescue thresholds are never user-editable.

## Constraints

- Deterministic: the same inputs give the same values; time comes from `Clock` or from the inputs.
- No logging of glucose, doses, meals or parameter values.
- Units: internal mg/dL; display conversion stays in the UI.

## Out of Scope

- The forecast engine and What-if simulation (`:forecast`), alerts, and UI. The meal absorption policy of [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only) is in scope since T08.29 (Behavior 12).
- Personal estimators (T08.5, T08.4) and the settings UI ([UI spec 0019](ui/README.md), later).
