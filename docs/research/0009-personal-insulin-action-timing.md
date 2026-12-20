# 0009 — Personal Insulin Action Timing: Phases, Default Curve and a Personal Fit

## Question

How should ddiary describe a rapid-acting insulin's action over time (onset, peak, visible duration, tail), and how can it estimate a person's own profile from CGM, dose and meal history? The note compares the 4-phase heuristic in [spec 6.2](../spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only) (steepest 5-min fall, flatness rules, fixed 10–20 % tail; open questions 10.1, 10.4, 10.8) with parametric, model-based and deconvolution approaches, checks feasibility on the owner's data and compares with diapilot. Nothing here is dose advice: every number describes how insulin acts or how an estimator behaves.

## Date

2026-12-20

## Sources

Primary sources (labels, peer-reviewed papers). Authors, journals, years and DOIs were checked against Europe PMC / PubMed Central records; S15 is a review, S32–S33 are practice documentation used only to describe how existing activity curves are parameterised.

1. **S1** Heise T, et al. Faster-acting insulin aspart: earlier onset of appearance and greater early PK/PD effects than insulin aspart. *Diabetes Obes Metab* 2015;17. [doi:10.1111/dom.12468](https://doi.org/10.1111/dom.12468)
2. **S2** Heise T, et al. Pharmacological properties of faster-acting insulin aspart vs insulin aspart in T1D receiving CSII. *Diabetes Obes Metab* 2017;19:208–215. [doi:10.1111/dom.12803](https://doi.org/10.1111/dom.12803)
3. **S3** FDA label, FIASP (insulin aspart), revised 06/2023. [accessdata.fda.gov 208751s020](https://www.accessdata.fda.gov/drugsatfda_docs/label/2023/208751s020lbl.pdf)
4. **S4** FDA label, LYUMJEV (insulin lispro-aabc), 2022. [accessdata.fda.gov 761109s004](https://www.accessdata.fda.gov/drugsatfda_docs/label/2022/761109s004lbl.pdf)
5. **S5** FDA label, HUMALOG (insulin lispro), 2025. [accessdata.fda.gov 020563s214](https://www.accessdata.fda.gov/drugsatfda_docs/label/2025/020563s214,205747s038lbl.pdf)
6. **S6** FDA label, NOVOLOG (insulin aspart), 03/2021. [accessdata.fda.gov 020986s093](https://www.accessdata.fda.gov/drugsatfda_docs/label/2021/020986s093lbl.pdf)
7. **S7** Leohr J, et al. PK and glucodynamics of URLi vs Humalog in T2DM. *Clin Pharmacokinet* 2020;59:1601–1610. [doi:10.1007/s40262-020-00901-2](https://doi.org/10.1007/s40262-020-00901-2)
8. **S8** Linnebjerg H, et al. PK and glucodynamics of URLi vs Humalog in younger adults and elderly patients with T1DM. *Clin Pharmacokinet* 2020;59:1589–1599. [doi:10.1007/s40262-020-00903-0](https://doi.org/10.1007/s40262-020-00903-0)
9. **S9** Mudaliar SR, et al. Insulin aspart: absorption kinetics and action profile compared with regular human insulin. *Diabetes Care* 1999;22:1501–1506. [doi:10.2337/diacare.22.9.1501](https://doi.org/10.2337/diacare.22.9.1501)
10. **S10** ter Braak EW, et al. Injection site effects on the PK and glucodynamics of insulin lispro and regular insulin. *Diabetes Care* 1996;19:1437–1440. [doi:10.2337/diacare.19.12.1437](https://doi.org/10.2337/diacare.19.12.1437)
11. **S11** Gagnon-Auger M, et al. Dose-dependent delay of the hypoglycemic effect of short-acting insulin analogs in obese subjects with T2D. *Diabetes Care* 2010;33:2502–2507. [doi:10.2337/dc10-1126](https://doi.org/10.2337/dc10-1126)
12. **S12** Walsh J, Roberts R, Heinemann L. Confusion regarding duration of insulin action: a potential source for major insulin dose errors by bolus calculators. *J Diabetes Sci Technol* 2014;8:170–178. [doi:10.1177/1932296813514319](https://doi.org/10.1177/1932296813514319)
13. **S13** Heinemann L. Variability of insulin absorption and insulin action. *Diabetes Technol Ther* 2002;4:673–682. [doi:10.1089/152091502320798312](https://doi.org/10.1089/152091502320798312)
14. **S14** Haidar A, et al. PK of insulin aspart in pump-treated subjects with T1D: reproducibility and effect of age, weight, and duration of diabetes. *Diabetes Care* 2013;36:e173–e174. [doi:10.2337/dc13-0485](https://doi.org/10.2337/dc13-0485)
15. **S15** Famulla S, et al. Insulin injection into lipohypertrophic tissue: blunted and more variable insulin absorption and action. *Diabetes Care* 2016;39:1486–1492. [doi:10.2337/dc16-0610](https://doi.org/10.2337/dc16-0610)
16. **S16** Gradel AKJ, et al. Factors affecting the absorption of subcutaneously administered insulin: effect on variability. *J Diabetes Res* 2018:1205121 (review). [doi:10.1155/2018/1205121](https://doi.org/10.1155/2018/1205121)
17. **S17** Koivisto VA, Felig P. Effects of leg exercise on insulin absorption in diabetic patients. *N Engl J Med* 1978;298(2). [doi:10.1056/NEJM197801122980205](https://doi.org/10.1056/NEJM197801122980205)
18. **S18** Basu A, et al. Time lag of glucose from intravascular to interstitial compartment in humans. *Diabetes* 2013;62(12):4083. [PMC3837059](https://pmc.ncbi.nlm.nih.gov/articles/PMC3837059)
19. **S19** Basu A, et al. Time lag of glucose from intravascular to interstitial compartment in type 1 diabetes. *J Diabetes Sci Technol* 2015;9(1). [doi:10.1177/1932296814554797](https://doi.org/10.1177/1932296814554797)
20. **S20** Schmelzeisen-Redeker G, et al. Time delay of CGM sensors: relevance, causes, and countermeasures. *J Diabetes Sci Technol* 2015;9(5). [doi:10.1177/1932296815590154](https://doi.org/10.1177/1932296815590154)
21. **S21** Hovorka R, et al. Nonlinear model predictive control of glucose concentration in subjects with type 1 diabetes. *Physiol Meas* 2004;25:905–920. [doi:10.1088/0967-3334/25/4/010](https://doi.org/10.1088/0967-3334/25/4/010)
22. **S22** Dalla Man C, et al. The UVA/PADOVA type 1 diabetes simulator: new features. *J Diabetes Sci Technol* 2014;8(1). [doi:10.1177/1932296813514502](https://doi.org/10.1177/1932296813514502)
23. **S23** Faggionato E, Schiavon M, Dalla Man C. Modeling between-subject variability in subcutaneous absorption of a fast-acting insulin analogue. *Metabolites* 2021;11:235. [doi:10.3390/metabo11040235](https://doi.org/10.3390/metabo11040235)
24. **S24** Bergman RN, Ider YZ, Bowden CR, Cobelli C. Quantitative estimation of insulin sensitivity. *Am J Physiol* 1979;236(6):E667. [doi:10.1152/ajpendo.1979.236.6.E667](https://doi.org/10.1152/ajpendo.1979.236.6.E667)
25. **S25** Kanderian SS, et al. Identification of intraday metabolic profiles during closed-loop glucose control in T1D. *J Diabetes Sci Technol* 2009;3:1047–1057. [doi:10.1177/193229680900300508](https://doi.org/10.1177/193229680900300508)
26. **S26** Ruan Y, et al. Modeling day-to-day variability of glucose–insulin regulation over 12-week home use of closed-loop insulin delivery. *IEEE Trans Biomed Eng* 2017;64(6). [doi:10.1109/TBME.2016.2590498](https://doi.org/10.1109/TBME.2016.2590498)
27. **S27** Ruan Y, et al. Faster insulin action is associated with improved glycaemic outcomes during closed-loop delivery and sensor-augmented pump therapy. *Diabetes Obes Metab* 2017;19:1485–1489. [doi:10.1111/dom.12956](https://doi.org/10.1111/dom.12956)
28. **S28** Bock A, François G, Gillet D. A therapy parameter-based model for predicting blood glucose concentrations in T1D. *Comput Methods Programs Biomed* 2015;118:107–123. [doi:10.1016/j.cmpb.2014.12.002](https://doi.org/10.1016/j.cmpb.2014.12.002)
29. **S29** Scheiner G. CGM retrospective data analysis. *Diabetes Technol Ther* 2016;18(S2):S2-14–S2-22 (clinical-experience methods). [doi:10.1089/dia.2015.0281](https://doi.org/10.1089/dia.2015.0281)
30. **S30** Bolli GB, Gerich JE. The "dawn phenomenon": a common occurrence in both NIDDM and IDDM. *N Engl J Med* 1984;310(12):746. [doi:10.1056/NEJM198403223101203](https://doi.org/10.1056/NEJM198403223101203)
31. **S31** Facchinetti A, Sparacino G, Cobelli C. Online denoising method to handle intraindividual variability of signal-to-noise ratio in CGM. *IEEE Trans Biomed Eng* 2011;58. [doi:10.1109/TBME.2011.2161083](https://doi.org/10.1109/TBME.2011.2161083)
32. **S32** OpenAPS documentation, [Understanding Insulin on Board calculations](https://openapsa.readthedocs.io/en/latest/docs/While%20You%20Wait%20For%20Gear/understanding-insulin-on-board-calculations.html) (practice documentation).
33. **S33** LoopDocs, [Algorithm: prediction](https://loopkit.github.io/loopdocs/operation/algorithm/prediction) (practice documentation).
34. **Owner data (not in the repository).** A read-only copy of the owner's diapilot backup database (about 162 days, 2026-07 to 2026-12; 1-min OOP2 CGM regridded to 5 min, pen and manual boluses, basal, meals with carbs, heart rate and steps), analysed at the owner's request ([D387](../journal.md)) with throwaway scripts outside the repository. Only aggregates appear here; no records are copied.
35. **Comparison: diapilot.** The owner's earlier app, read after the sources above ([D225](../journal.md)): `docs/insulin-model.md`, `CLAUDE.md` (the "timing from every dose, amplitude from corrections" section), `docs/audit-findings.md`, `JOURNAL.md`, and the code files `SegmentLandmarksV1.kt`, `ManualInsulinParamsV1.kt` and `Iob.kt`. Nothing is copied.

## Findings

### Primary sources

- **PK is not PD.** Plasma insulin peaks well before the glucose-lowering effect: Fiasp plasma Tmax about 63 min vs glucose-infusion-rate (GIR) peak about 122 min at 0.2 U/kg (`research` [S3]); aspart abdomen Tmax 52 vs GIR Tmax 94 min (`research` [S9]). CGM sees the glucose effect, so ddiary's phases belong on the PD curve (`hypothesis`, follows from the above).
- **Label and clamp timing (means, euglycaemic clamp):**

| Insulin | Dose / population | Onset | GIR peak | Return to baseline / duration | Source |
|---|---|---|---|---|---|
| Fiasp | 0.1 / 0.2 / 0.4 U/kg, T1D | ~20 / ~17 / ~16 min | ~91 / ~122 / ~133 min | ~5 / ~6 / ~7 h | `research` [S3] |
| Lyumjev | 7 / 15 / 30 U, healthy | ~17 / ~17 / ~15 min | ~120 / ~138 / ~174 min | ~4.6 / ~6.2 / ~7.3 h | `research` [S4] |
| Fiasp vs aspart | 0.15 U/kg pump bolus, T1D | early 50 % GIRmax 41 vs 52 min | 112 vs 131 min | late 50 % GIRmax 215 vs 239 min | `research` [S2] |
| URLi vs Humalog | 15 U, T2D | 32 vs 45 min | — | duration 387 vs 405 min | `research` [S7] |
| Aspart vs regular | 0.2 U/kg, healthy, abdomen / deltoid / thigh | — | 94 / 111 / 145 min (aspart) | abdomen up to 34 min shorter | `research` [S9] |
| NovoLog | 0.15 U/kg, T1D | — | 1–3 h | 3–5 h | `research` [S6] |

- **Definitions differ.** "Onset" may be the first measurable GIR rise, early 50 % GIRmax or a model dead time; "duration" may be return to baseline or late 50 % GIRmax. Clamp insulin action time is shorter than free-living duration of insulin action; Walsh et al. put the latter at about 5–6 h for most bolus doses (`research` [S12]).
- **Late action is large, not 10–20 %.** In a 15 U clamp about 31 % (URLi) and 43 % (Humalog) of total glucose infused came after 4 h (`research` [S7], fractions computed from reported values); URLi action beyond 4 h was 44–54 % lower than Humalog in T1D (`research` [S8]); about 40 % of aspart activity remains at 3 h (`research` [S12], reading [S9]). No source supports a fixed 10–20 % tail.
- **Dose dependence.** Larger doses peak later and last longer: Fiasp peak 91 → 133 min and return 5 → 7 h from 0.1 to 0.4 U/kg (`research` [S3]); Lyumjev 120 → 174 min and 4.6 → 7.3 h from 7 to 30 U (`research` [S4]); lispro GIR Tmax 130 / 175 / 245 min at 10 / 30 / 50 U in obese T2D (`research` [S11]).
- **Variability.** Within-subject day-to-day CV about 18–27 % for PD measures (`research` [S3], [S4], [S13]); aspart Tmax intra-subject CV about 27 % in pump-treated T1D, slower absorption with higher BMI (`research` [S14]); free-living time-to-peak insulin action varied 27–48 % day to day (`research` [S26]).
- **Site, lipohypertrophy, exercise.** Analogue site differences are moderate (GIR Tmax 94–145 min across sites for aspart, not statistically different; lispro longer from deltoid/thigh) (`research` [S9], [S10]). Lipohypertrophic tissue blunted effect (AUC_GIR 0–4 h 625 vs 775 mg/kg) and raised within-subject CV (57 % vs 23 %) without changing Tmax (`research` [S15]). Leg exercise raised absorption from a leg depot by 135 % in the first 10 min (`research` [S17], regular insulin); heat speeds absorption (`research` [S16], review). Activity handling as a whole is research 0013 (Activity epic): no default activity term.
- **Models in use.** OpenAPS/Loop use an exponential activity curve set by peak time and total duration (rapid 75 min, ultra-rapid 55 min, duration 5–6 h) (practice documentation [S32], [S33]); onset is not a parameter, so a dead time is needed. Hovorka and UVA/Padova chain subcutaneous compartments into remote action (`research` [S21], [S22]); a population lispro fit gave delay 5.6 min and k_a2 0.0128 min⁻¹ (`research` [S23]). Free-living CGM plus pump data gave time-to-peak insulin action of 72–79 min (`research` [S27]).
- **What CGM can identify.** CGM change mixes insulin, meals, endogenous production (dawn rise in most T1D, `research` [S30]), counter-regulation and sensor lag of about 5–10 min (`research` [S18]–[S20]). Free-living identification is weak without plasma insulin or strong priors (`research` [S25], [S28]); the one CGM-only success used 12 weeks and MCMC (`research` [S26]). No paper gives numeric "flat before correction" criteria or a minimum episode count (`research` [S29] is qualitative).
- **The steepest CGM fall is not the action peak.** In the minimal model the fall rate is remote insulin action times glucose (`research` [S24]), so the steepest fall comes before the action peak, earlier the higher the start; a single largest 5-min difference is an extreme value of a noisy derivative (`hypothesis`; noise per `research` [S31]).

### Owner data

All `observation (owner data, exploratory, 2026-12-20)`; Fiasp is the only rapid insulin in the data.

- 880 bolus events after removing air shots and merging duplicates. No injection-site field exists anywhere, and no product change is recorded.
- **Strict tier** (no carbs −2 h to +4 h, no other bolus ±4 h, CGM ≥ 90 %): 4 episodes pass; 769 boluses fail on carbs alone. A personal curve cannot be estimated at this tier.
- **Relaxed tiers** (carbs and bolus windows shortened to ±2–3 h): 17–60 episodes. First visible fall about 20–28 min, steepest fall about 50–60 min (raw and smoothed agree once n ≥ 17), slope flattening about 110–180 min; the nadir sits at the window end, so it is truncated.
- Duration and tail beyond 3 h are measurable only in the 4 strict episodes (flattening near 3 h, nadir about 4 h): not estimable in practice. A time-of-day split is possible only at the loosest tier (10–19 episodes per 6-h bucket).
- Read against the labels: the steepest fall (50–60 min) precedes the Fiasp GIR peak (91–133 min) as the minimal-model argument predicts.
- **The owner's own reading** (`observation`, [D300](../journal.md)): the fall starts about 30 min after the injection, is steepest in roughly the hour after that and is mostly done by about 2.5 h. It matches the relaxed-tier onset and steepest fall above; it is shorter than the clamp tail and diapilot's amplitude reading below.
- **Site** (`observation`, [D302](../journal.md)): in the abdomen the action starts later and lasts longer, in the arm it is faster and shorter. Aspart clamps found the abdomen faster ([S9]); a past abdominal lipodystrophy zone (diapilot records it as resolved before July 2026) is one possible reason. The site is logged from 2026-12-20.

### Comparison with diapilot

All numbers `observation (diapilot backtest)` on the owner's data.

- **Method.** A per-dose landmark reader (onset, steepest fall, slowdown, tail end) on every dose, window closed only by the next injection (cap 240 min), food-confounded landmarks down-weighted, then a curve synthesised from the landmark medians; a fixed 20 % post-plateau tail share came from the owner's description.
- **Result and contradiction.** The applied shape was onset 11, peak 43, end 129 min (Kaplan–Meier tail over censored doses). Reading amplitude on 5 doses with 7 h of nothing else showed the fall continuing to a shelf at 240–300 min, and a trajectory fit preferred a curve stretched about ×2.5 (peak about 128, end about 283 min). The landmark end was also biased short by censoring and by reactive interventions.
- **Every dose vs clean episodes.** diapilot read each landmark on its own window on every dose, closing the window only at the next injection and down-weighting landmarks a meal was acting on; this read the onset on all trusted doses where only two thirds had a clean 90-min window. Its caveats: refused doses are not random (a line that never breaks is 18 % of doses with food nearby vs 1 % without), the tail is biased short by censoring and by the owner's reactive interventions, and the steepest fall precedes the action peak. ddiary keeps both sources as estimator arms ([D303](../journal.md)).
- **Lessons used here.** Shape and amplitude trade off (a too-fast curve is compensated by a too-weak ISF); dose dependence was confounded with meal size and deferred; no per-site handling ever existed because no site was logged.

### Recommendation

Decided by the model lead; all estimator thresholds are `hypothesis` until backtested.

1. **Phases are defined on the glucose-effect (PD) curve** that CGM sees, not on plasma insulin (`research` [S3], [S9]).
2. **First implementation: a default parametric action curve per insulin product**, parameterised from label and clamp profiles (onset, GIR peak, return to baseline; `research` [S3], [S4], [S6], [S9], [S12]), used for IOB and the forecast ([research 0010](0010-isf-carb-factor-iob-cob.md)). The curve family (exponential with peak, duration and a dead time) is a modelling choice; its closed form is verified against the label curves in module spec 0011.
3. **Personal timing (experimental).** One parametric curve per insulin with the label curve as the prior and personal weight n/(n+5), fitted from two arms that are backtested against each other and the default ([D303](../journal.md)): (a) clean correction episodes with a per-episode amplitude and linear drift; (b) every non-air-shot dose read phase by phase (window closed only by the next injection, meal-masked phases dropped or down-weighted for that phase only, tails past the window censored). Onset, peak, visible end and tail are derived from the one curve (onset = dead time + time to 10 % of peak activity; peak = lag-corrected curve peak; visible end = 90 % cumulative effect; tail = 1 − cumulative effect at the visible end). The estimator is `hypothesis` until backtested on ddiary's own data, is shown as experimental, and never replaces the default silently.
4. **The spec heuristic stays only as a cross-check and explanation** ("on your CGM the steepest fall came at X min"); the steepest CGM fall is not the action peak.
5. **The fixed 10–20 % tail is dropped** as unsupported; the tail is a derived quantity of the fitted curve.
6. **Dose dependence** is recorded as a later `hypothesis` term (the effect itself is `research` [S3], [S4], [S11]).
7. **Settable defaults of the experimental estimator** (all `hypothesis`): episode selection — 30 min before the dose with smoothed |slope| ≤ 0.03 mmol/L/min (≈ 0.15 per 5 min) and range ≤ 0.6 mmol/L, no carbs in the 3 h before (4 h after a fat- or protein-heavy meal), earlier bolus insulin on board below 10 % of the new dose, not 04:00–09:00 local (dawn, `research` [S30]), no logged exercise in the 2 h before or during (research 0013 (Activity epic)), starting glucose ≥ 8 mmol/L, and no meal or bolus for peak time + 60 min (onset and peak) or 4 h (visible end and tail). Display as "personal" once n ≥ 8 clean episodes, counted separately for onset/peak and for visible end/tail.
8. **Per site.** Needs the site logged per dose; the owner's history has none. Per-site curves are pooled toward the all-sites curve and shown separately only at n ≥ 10 clean episodes for that site with an interval that excludes the all-sites value (`hypothesis`; telling apart a 30-min difference needs about 16–35 episodes per site, own power calculation). Lipohypertrophy is a variability flag, not a timing profile (`research` [S15]).
9. **Owner data:** Fiasp onset and steepest fall are visible on relaxed tiers only; duration and tail are not estimable from clean episodes under the current logging (`observation (owner data, exploratory, 2026-12-20)`).
10. **IOB tail (resolved by the owner):** the D296 default left 27–32 % of a dose at 3 h; the owner's visible fall is mostly done by 2.5 h, and a slow meal can bring a hypo about 40 min after the injection, while clamps and diapilot's long clean doses show action to 4–5 h. He chose peaks 55 / 75 min over 300 min (9 % / 16 % left at 3 h), with the caveat that a shorter curve can miss a late low ([D308](../journal.md), [spec 10.12](../spec.md#10-open-questions-for-the-next-iteration)).

## Confidence and caveats

- **High:** label/clamp timings and their dose dependence; PK ≠ PD; CGM lag range; large between-episode variability; the lipohypertrophy effect.
- **Medium:** late-action fractions (one T2D 15 U study plus a secondary reading of aspart data); analogue site effects (healthy-volunteer clamps, no buttock data).
- **Low / not verified:** the closed form of the exponential activity curve (practice documentation only); Hovorka population absorption time (full text not read); a Libre 2-specific lag; heat figures taken from a review.
- **Gaps:** no published flatness criteria or minimum episode counts; no study validating CGM-only per-episode timing against clamp PD in the same people; exercise data are from regular insulin (1978).
- **Owner data:** N = 1, exploratory, Fiasp only, no site, no local UTC offset in the source (Europe/Warsaw assumed); CGM coverage fell to 54–75 % in Oct–Dec. The analysis used the 1-min OOP2 stream; ddiary's model reads Level A glucose through `:diary` (ddiary's own calibrated values, [research 0008](0008-libre2-meter-calibration-backtest.md)), so the personal fit must be re-run on ddiary's own data.
- **Scope:** clamp numbers are priors and plausibility bounds, not targets. Nothing here is dose advice.

## Used by

- [Spec 6.2](../spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only) (insulin timing), [spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only) (IOB from the activity curve), [spec 10.1, 10.4, 10.8](../spec.md#10-open-questions-for-the-next-iteration).
- [Research 0010](0010-isf-carb-factor-iob-cob.md) (IOB), module spec 0011 (`:model`, planned), [T08.5](../tasks/C08/T08.5-model-personal-insulin-timings.md); journal [D291](../journal.md).
