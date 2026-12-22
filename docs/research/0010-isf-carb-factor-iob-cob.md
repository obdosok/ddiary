# 0010 — ISF, Carbohydrate Impact Factor, IOB and COB

## Question

Are the carbohydrate impact factor ($K_{\text{carb}}$, [spec 6.3](../spec.md#63-carbohydrate-impact-factor-effect-of-1-g-of-carbs-on-blood-glucose-level-f-full-only)), the daily-balance ISF ([spec 6.4](../spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only)) and IOB/COB ([spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)) physiologically sound and estimable? What should the first deterministic implementation use, and what stays experimental? Physiology and published methods first, then the owner's data, then diapilot as a comparison. Nothing here is a dose recommendation: ISF and $K_{\text{carb}}$ serve retrospective analysis and the visual forecast only.

## Date

2026-12-20

## Sources

Primary unless marked; "abstract" means only the abstract or a summary was read.

1. **S1** Hovorka R, et al. Nonlinear model predictive control of glucose concentration in subjects with type 1 diabetes. *Physiol Meas* 2004;25(4):905–920. [doi:10.1088/0967-3334/25/4/010](https://doi.org/10.1088/0967-3334/25/4/010) (parameter values read from S2).
2. **S2** Naik VV, et al. Advanced hybrid AID system based on successive linearization MPC: the UniBE system. [arXiv:2512.05827](https://arxiv.org/abs/2512.05827) (2025), Table 4 (secondary reproduction of S1).
3. **S3** Wilinska ME, et al. Simulation environment to evaluate closed-loop insulin delivery systems in type 1 diabetes. *J Diabetes Sci Technol* 2010;4(1):132–144. [doi:10.1177/193229681000400117](https://doi.org/10.1177/193229681000400117)
4. **S4** Dalla Man C, Rizza RA, Cobelli C. Meal simulation model of the glucose-insulin system. *IEEE Trans Biomed Eng* 2007;54(10):1740–1749. [doi:10.1109/TBME.2007.893506](https://doi.org/10.1109/TBME.2007.893506) (values read from S5).
5. **S5** Wolfram System Modeler, [BioChem MealSimulation ModelParametersHealthy](https://reference.wolfram.com/system-modeler/libraries/BioChem/BioChem.Examples.MealSimulation.ModelParametersHealthy.html) (secondary reproduction of S4).
6. **S6** Walsh J, Roberts R, Bailey T. Guidelines for optimal bolus calculator settings in adults. *J Diabetes Sci Technol* 2011;5(1):129–135. [doi:10.1177/193229681100500118](https://doi.org/10.1177/193229681100500118)
7. **S7** Davidson PC, et al. Analysis of guidelines for basal-bolus insulin dosing: basal insulin, correction factor, and carbohydrate-to-insulin ratio. *Endocr Pract* 2008;14(9):1095–1101. [doi:10.4158/EP.14.9.1095](https://doi.org/10.4158/EP.14.9.1095) (formulas read from S8).
8. **S8** King AB, et al. A review of insulin-dosing formulas for CSII for adults with type 1 diabetes. *Curr Diab Rep* 2016;16:83. [doi:10.1007/s11892-016-0772-0](https://doi.org/10.1007/s11892-016-0772-0)
9. **S9** Walsh J, Roberts R, Heinemann L. Confusion regarding duration of insulin action. *J Diabetes Sci Technol* 2014;8(1):170–178. [doi:10.1177/1932296813514319](https://doi.org/10.1177/1932296813514319)
10. **S10** Mudaliar SR, et al. Insulin aspart: a fast-acting analog of human insulin. *Diabetes Care* 1999;22(9):1501–1506. [doi:10.2337/diacare.22.9.1501](https://doi.org/10.2337/diacare.22.9.1501) (abstract)
11. **S11** Hinshaw L, et al. Diurnal pattern of insulin action in type 1 diabetes. *Diabetes* 2013;62(7):2223–2229. [PMC3712033](https://pmc.ncbi.nlm.nih.gov/articles/PMC3712033) (abstract)
12. **S12** Porcellati F, et al. Thirty years of research on the dawn phenomenon. *Diabetes Care* 2013;36(12):3860–3862. [doi:10.2337/dc13-2088](https://doi.org/10.2337/dc13-2088)
13. **S13** Ruan Y, et al. Variability of insulin requirements over 12 weeks of closed-loop insulin delivery in adults with T1D. *Diabetes Care* 2016;39(5):830–832. [doi:10.2337/dc15-2623](https://doi.org/10.2337/dc15-2623) (abstract)
14. **S14** Riddell MC, et al. Exercise management in type 1 diabetes: a consensus statement. *Lancet Diabetes Endocrinol* 2017;5(5):377–390. [doi:10.1016/S2213-8587(17)30014-1](https://doi.org/10.1016/S2213-8587(17)30014-1)
15. **S15** Yki-Järvinen H, Helve E, Koivisto VA. Hyperglycemia decreases glucose uptake in type I diabetes. *Diabetes* 1987;36(8):892–896 (abstract).
16. **S16** Johansen K, Svendsen PA, Lørup B. Variations in renal threshold for glucose in type 1 diabetes. *Diabetologia* 1984;26:180–182. [doi:10.1007/BF00252403](https://doi.org/10.1007/BF00252403) (abstract)
17. **S17** Roversi C, et al. Modeling carbohydrate counting error in type 1 diabetes management. *Diabetes Technol Ther* 2020;22(10):749–759. [doi:10.1089/dia.2019.0502](https://doi.org/10.1089/dia.2019.0502) (re-analyses Brazeau 2013, [doi:10.1016/j.diabres.2012.10.024](https://doi.org/10.1016/j.diabres.2012.10.024)).
18. **S18** Wolpert HA, et al. Dietary fat acutely increases glucose concentrations and insulin requirements in T1D. *Diabetes Care* 2013;36(4):810–816. [doi:10.2337/dc12-0092](https://doi.org/10.2337/dc12-0092)
19. **S19** Bell KJ, et al. Impact of fat, protein, and glycemic index on postprandial glucose control in T1D. *Diabetes Care* 2015;38(6):1008–1015 (abstract).
20. **S20** Schiavon M, et al. A new index of insulin sensitivity from glucose sensor and insulin pump data. *Diabetes Technol Ther* 2023;25(4):270–278. [doi:10.1089/dia.2022.0397](https://doi.org/10.1089/dia.2022.0397)
21. **S21** Battelino T, et al. Clinical targets for CGM data interpretation: International Consensus on Time in Range. *Diabetes Care* 2019;42(8):1593–1603. [doi:10.2337/dci19-0028](https://doi.org/10.2337/dci19-0028)
22. **S22** Phelan H, et al. ISPAD Clinical Practice Consensus Guidelines 2022: sick day management. *Pediatr Diabetes* 2022;23:912–925. [doi:10.1111/pedi.13415](https://doi.org/10.1111/pedi.13415) (fragments)
23. **Owner data (not in the repository).** The same read-only copy of the owner's diapilot backup database as [research 0009](0009-personal-insulin-action-timing.md) (about 162 days; 1-min OOP2 and 5-min CGM streams, 80 meter checks, boluses, basal, meals with carbs), analysed at the owner's request ([D387](../journal.md)) outside the repository. Aggregates only; the database holds no body weight.
24. **Comparison: diapilot.** Read after the sources above ([D225](../journal.md)): `docs/insulin-model.md`, `docs/food-model.md`, `docs/sensitivity-factors.md`, `docs/local-api.md`, `docs/libre2-path.md`, `docs/audit-findings.md`, `CLAUDE.md`, `JOURNAL.md`, and the code files `DailyBalanceIsfV1.kt`, `DailyDiscrepancy.kt`, `CarbsCalibration.kt`, `CarbSensitivityPriorV1.kt`, `MeasurementStreamCore.kt`, `Iob.kt` and `Simulator.kt`. Nothing is copied.

## Findings

### Primary sources

- **$K_{\text{carb}}$: the volume text is wrong as written.** Model glucose distribution volumes are well below the spec's 0.19–0.27 L/kg:

| Model | Distribution volume | Bioavailability | Gut absorption | Source |
|---|---|---|---|---|
| Hovorka 2004 | 0.16 L/kg | 0.8 | gamma-2, τ = 40 min | `research` [S1], [S2] |
| Wilinska 2010 virtual population | median 0.15 L/kg | 70–120 %, plus 20 % between occasions | median peak about 40 min | `research` [S3] |
| Dalla Man 2007, healthy mean | 0.188 L/kg | 0.9 | nonlinear gastric emptying | `research` [S4], [S5] |

  - Instant mass balance with these values gives about 480–500/BW mg/dL per g (`hypothesis`, algebra on [S2], [S5] values).
  - The real net rise is smaller, because absorption is spread over hours while insulin-independent uptake, insulin-dependent uptake and renal loss continue (`research` [S1], [S3], [S4], model structure). $K_{\text{carb}}$ is therefore an apparent parameter, not a volume constant.
- **Where 280–300/BW comes from.** Population dosing formulas give a correction factor (CF, per U) and a carb ratio (CIR, g per U), both scaled by TDD, so their ratio cancels TDD (`research` [S6]–[S8]; the ratio follows by algebra):

| Formula set | CF | CIR | CF/CIR (mg/dL per g) |
|---|---|---|---|
| Davidson 2003 | 1724/TDD | 2.8 × weight [lb]/TDD | 279/BW |
| Davidson 2008 | 1694/TDD | 2.8 × weight [lb]/TDD | 274/BW |
| Walsh 2011 | 1960/TDD | 5.7 × weight [kg]/TDD | 344/BW |

  - In mmol/L the range is about 15–19/BW per g. The spec's 280–300/BW reproduces Davidson; Walsh gives about 20 % more.
  - $K_{\text{carb}}$ = ISF/ICR is the definitional basis of these formulas, not a law of physiology; they were derived from retrospective data on well-controlled pump users (`research` [S6], [S8]).
- **The weight table has no primary source.** Its bands match only a patient-education table; against the spec's own formula it runs 20–50 % low in the lighter bands (`hypothesis`, algebra).
- **Population ISF.** TDD-scaled correction factors: Davidson 1700/TDD (1724 in 2003, 1694 in 2008) and Walsh 1960/TDD mg/dL per U (109/TDD mmol/L per U) (`research` [S6]–[S8]). No primary source was found for an "1800 rule", for "100/TDD mmol/L", or for a weight-only ISF.
- **Basal is about half of TDD** (47.8 % in Walsh's best-controlled tertile; 27–58 % across cohorts) and is absent from the spec's daily balance (`research` [S6], [S8]).
- **The daily balance is biased.** A full 24-h balance adds net endogenous appearance, basal action, renal loss above an individual threshold (6.0–14.3 mmol/L; model 9 mmol/L), exercise disposal and unlogged hypo treatments (`research` [S1], [S14], [S16]). The spec's ISF_day equals true sensitivity only if basal exactly cancels endogenous output and the other terms are zero; a 10 % basal mismatch moves it about 10 % (`hypothesis`, algebra).
- **Carb counting dominates the numerator.** Error SD is about 16–17 g per meal, larger meals are underestimated (`research` [S17]); over 4 meals that is about 17 % of a typical daily ISF before any other error (`hypothesis`, algebra). High-fat dinners needed about 42 % more insulin (individual −17 % to +108 %) (`research` [S18]); fat, protein and GI change size and timing (`research` [S19]).
- **Identifiability.** One daily balance has at least two unknowns; with $K_{\text{carb}}$ fixed, ISF_day ≈ $K_{\text{carb}}$ × (carbs / bolus), so it mostly returns the assumed factor times the logged carb ratio (`hypothesis`, algebra). Multi-day regression separates them only when the carb-to-insulin ratio varies between days (`hypothesis`).
- **Modifiers.** Exercise raises sensitivity for 24–48 h (`research` [S14]); diurnal patterns are individual (`research` [S11]); dawn rise about 15–25 mg/dL (`research` [S12]); 24 h of hyperglycaemia lowered glucose uptake (`research` [S15]); illness changes requirements without a quantified ISF change (`research` [S14], [S22]); within-person CV of daily insulin need about 17 % (`research` [S13]). Activity as a model term: research 0013 (Activity epic) found no default term.
- **Meal-level alternatives.** A model-based sensitivity index from CGM and pump data correlated R = 0.83 with the oral minimal model, excluding meals outside 60–200 mg/dL or with |rate| > 2 mg/dL/min (`research` [S20]).
- **IOB.** IOB is residual bolus action; clamp action time is shorter than free-living duration of insulin action, best estimated at 5–6 h for most doses and 6–6.5 h above about 0.2 U/kg; settings of 2–3 h cause calculator errors (`research` [S9]). No source puts basal in IOB (`research` [S9]). Abdominal aspart acted faster and shorter with 10–14 % less total glucose infused (`research` [S10]).
- **COB.** The Hovorka gut model is a gamma-2 appearance, $U_G(t) = D \cdot A_G \cdot t \cdot e^{-t/\tau} / \tau^2$ with τ = 40 min and $A_G$ = 0.8 (`research` [S1], [S2]); absorbed fraction about 80 % at 2 h and 94 % at 3 h (`hypothesis`, algebra). Tying τ to meal composition is not validated (`hypothesis`; Forecast epic research 0011).

### Owner data

All `observation (owner data, exploratory, 2026-12-20)`; absolute personal ISF and $K_{\text{carb}}$ values are left out.

- **Daily balance, 72 usable 04:00 → 04:00 pairs** (91 of 156 CGM days have a quiet 04:00 anchor). The 04:00-to-04:00 glucose change is tiny next to the carb term, so for any assumed $K_{\text{carb}}$ from 0.16 to 0.25 mmol/L/g ISF_day correlates r = 0.93–0.97 with carbs per unit of bolus. A joint least-squares fit of the daily change on carbs and bolus gives both coefficients near zero: the day-level balance is not identifiable. Basal is almost constant, so it carries no information.
- **Drift** (`observation (owner data, exploratory, 2026-12-20)`, monthly medians of days with logged insulin): rapid insulin per day rose from about 17 U in July to 33–37 U in September–November and was about 29 U in December; basal rose from 18 U to 24–25 U in November; logged carbs per unit of rapid insulin fell from about 10.9 g/U in July to 4.0 g/U in October and 3.8 g/U in November and was 5.0 g/U in December. Logged carbs per day were lower in November (about 132 g vs 157–187 g), so part of that month's drop may be unlogged food. This matches the owner's account ([D301](../journal.md)).
- **Two estimators disagree.** ISF_day is clearly lower than the per-unit drop of clean correction episodes; matching them would need an implausibly large $K_{\text{carb}}$. Candidates (unlogged carbs, an unmodelled background term, lower sensitivity at meal-sized doses) are unresolved.
- **Correction episodes.** 4 strict and 17–60 relaxed episodes ([research 0009](0009-personal-insulin-action-timing.md)); the per-unit drop at 3 h was about 1.5 times larger in the 4 strict small-dose episodes than in the 17 relaxed ones (small n, meal tails, possible dose nonlinearity).
- **Window counts for the joint fit** (`observation (owner data, exploratory, 2026-12-21)`, 161 CGM days, 868 logged meals with carbs; T08.28):
  - **Strict windows:** 5 h, no other meal from 3 h before, the meal bolus the only bolus, IOB under 0.5 U at the start, plus coverage, stability and hypo checks. They left 1 meal window of 804 candidates and 3 correction windows of 65. Isolation alone passed 59 of 804 meals (7 %).
  - **With every bolus modelled instead:**

    | Window, isolation | Meal windows | Uncovered meals | Correction windows |
    | :--- | :--- | :--- | :--- |
    | 5 h, 3 h before | 22 | 1 | 21 |
    | 4 h, 2 h before | 54 | 8 | 44 |
    | 5 h, none before | 83 | 14 | 89 |

  - **Collinearity:** over these windows, carbs absorbed and insulin action correlate at only r = 0.17–0.26. The r = 0.93–0.97 above is a per-day ratio (carbs per unit of bolus), not window sums. A window fit is therefore not collinear by construction.
  - **Remaining weakness:** the uncovered meals that pin $K_{\text{carb}}$ stay few.
  - **Status:** a rough read-only count, orders of magnitude only.
- **CGM stream.** Against 48 meter checks the 1-min OOP2 stream had MARD 10.8 %; the 5-min `libre_ble` stream was compressed against it (fit ≈ 0.69 · oop2 + 1.12, r = 0.95), so any ISF read from that stream would be about 30 % smaller.

### Comparison with diapilot

All numbers `observation (diapilot backtest)` on the owner's data.

- **$K_{\text{carb}}$:** one global constant (total rise per gram) chosen by the owner; deconvolution routes agreed within about ±10 %, while the per-gram peak fell with meal size. A weight-scaled prior was written but never applied. Fat and protein added no amplitude (n = 76).
- **ISF history:** an all-history episode median was wrong because pre-food-log meal boluses passed as corrections; tagged corrections (7 doses) and a replay fit were removed after walk-forward tests (worse shape, more false hypo alarms); a daily balance with a 04:00 boundary, a 10-day median and simple dirty-day rules (too few carbs or units) became the adaptive arm. A 7-day window had the lowest bias. A 4-day window once produced a value about a third of the August one and broke the app; a manual ISF stayed the applied default.
- **Identifiability:** per-episode ISF fitted 0 of 42 cycles inside a 0.6–2.0× corridor; walk-forward ISF followed the corridor centre; a too-fast insulin curve was compensated by a too-weak ISF; basal was degenerate with dawn (r = 0.93); sensitivity drifted by about a third in 1.5 months.
- **IOB and COB:** IOB = bolus units × (1 − cumulative action of the applied curve), basal never included; COB from the same food curve as the forecast. Activity was zeroed in the model (a measured term raised false alarms 22 %).
- **Stream:** analytics used the calibrated 5-min series, not the 1-min OOP2 stream.

### Recommendation

Decided by the model lead.

1. **$K_{\text{carb}}$:** the default is an apparent prior from body weight within the published CF/CIR range of 274–344/BW mg/dL per g (≈ 15–19/BW mmol/L per g; `research` [S6]–[S8]). The volume-based text and the weight table are dropped. A manual value always takes priority. A personal $K_{\text{carb}}$ is learned only jointly with ISF (item 4), never from the daily balance alone.
2. **ISF default before data:** a population default from the published TDD relation, 1700–1960/TDD mg/dL per U (≈ 94–109/TDD mmol/L per U; `research` [S6]–[S8]), with TDD from the diary's logged insulin; the exact constant is set in module spec 0011. A weight-only starting ISF has no primary source (`hypothesis`). A manual ISF always wins.
3. **Personal ISF (experimental):** from clean correction episodes (the [research 0009](0009-personal-insulin-action-timing.md) selection; the episode value is the fitted per-episode amplitude), median, reported by starting-glucose band (proposed below 9, 9–14 and above 14 mmol/L, around the renal threshold, `research` [S1], [S16]). Dirty-day rules (`hypothesis` unless tagged): CGM coverage ≥ 70 % (a metrics rule used as a proxy, `research` [S21]); exclude suspected unlogged hypo treatment (CGM below 3.9 mmol/L then a rise without logged carbs); exercise days plus the following 24–48 h (`research` [S14]); illness tags (`research` [S14], [S22]); long time above the renal threshold (`research` [S16]); high-fat evening meals (`research` [S18]). The estimator is `hypothesis` until backtested on ddiary's own data and never replaces the default or the manual value silently. A 7–10 day rolling window is kept as a `hypothesis` setting.
4. **Later: a joint multi-day fit** of ISF, $K_{\text{carb}}$ and an intercept (basal minus endogenous output) with the priors of items 1–2 and shrinkage; it reports non-identifiability (low spread of the carb-to-insulin ratio) and then declines to update (`hypothesis`). Settled as a window fit over corrections, uncovered meals and covered meals ([spec 0011](../specs/0011-model.md) Behavior 13, T08.28, [D402](../journal.md)).
5. **Daily-balance ISF is a personal estimate with stated caveats** (the owner's method, [D304](../journal.md); supersedes the earlier consistency-check-only reading). It integrates a whole day, so it does not depend on the insulin curve shape, and it shows sensitivity drift over time. Caveats, all kept visible: it assumes basal cancels endogenous output; it reads $K_{\text{carb}}$ times the logged carbs per unit (owner data r 0.93–0.97), so it needs complete food logging and moves with the assumed $K_{\text{carb}}$; carb-count noise is about 17 %; glycosuria and unlogged hypo treatments bias it. Dirty days are dropped, never clamped ([spec 10.4](../spec.md#10-open-questions-for-the-next-iteration): quiet anchors, CGM coverage, at least 40 g carbs and 4 U bolus, suspected unlogged food or hypo treatment, illness). The per-day value and its rolling median are shown as a drift view; the estimator is `hypothesis` until backtested.
6. **IOB = bolus insulin only**, from the [research 0009](0009-personal-insulin-action-timing.md) action curve; default duration of action 5–6 h (`research` [S9]). Air shots are excluded; basal is a separate input.
7. **COB:** the Hovorka gut model is the first deterministic absorption (`research` [S1], [S2]); composition-dependent absorption stays `hypothesis` (Forecast epic research 0011).
8. **Activity:** no default term (research 0013 (Activity epic)); activity days are only excluded from estimation.
9. **Per-site ISF:** `hypothesis`; the 10–14 % site difference in total effect (`research` [S10]) is too weak for a default, and the site must first be logged per dose.

## Confidence and caveats

- **High:** model volume and bioavailability values; the algebra showing 280–300/BW is a CF/CIR ratio; the structural bias of the daily balance; duration-of-action ranges; carb-count error size.
- **Medium:** Hovorka and Davidson values taken from reproductions or a review rather than the originals; several sources read as abstracts.
- **Low / absent:** no primary source for the weight table, the "1800 rule" or a weight-only ISF; no clamp day-to-day ISF CV in T1D; no quantified illness effect; no published minimum episode or day count.
- **CGM stream:** ddiary's model reads Level A glucose through `:diary` (ddiary's own calibrated values, [research 0008](0008-libre2-meter-calibration-backtest.md)). diapilot estimated on a calibrated 5-min stream, while the owner-data analysis found diapilot's 5-min `libre_ble` stream compressed against the 1-min OOP2 stream and the meter (fit ≈ 0.69 · oop2 + 1.12). Amplitude parameters (ISF, $K_{\text{carb}}$) therefore depend on the stream and must be re-estimated on ddiary's own data; numbers from either source do not transfer.
- **Owner data:** N = 1, exploratory; no body weight, no injection site, no local UTC offset; CGM coverage 54–75 % in Oct–Dec.
- **Not a medical device:** nothing here is a dose recommendation.

## Used by

- [Spec 6.3](../spec.md#63-carbohydrate-impact-factor-effect-of-1-g-of-carbs-on-blood-glucose-level-f-full-only), [spec 6.4](../spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only), [spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only) (IOB/COB), [spec 10.4, 10.8](../spec.md#10-open-questions-for-the-next-iteration).
- Module spec 0011 (`:model`, planned), [T08.4](../tasks/C08/T08.4-model-kcarb-isf-and-iob-cob.md); journal [D292](../journal.md)–[D294](../journal.md).
