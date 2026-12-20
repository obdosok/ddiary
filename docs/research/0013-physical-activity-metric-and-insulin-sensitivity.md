# 0013 — Physical Activity: Chart Metric, Manual Record and Insulin Sensitivity

## Question

1. Which activity metric is drawn as the activity line on the chart, and on what scale ([spec 10.6](../spec.md#10-open-questions-for-the-next-iteration))?
2. Which fields does a manual activity record hold ([spec 10.11](../spec.md#10-open-questions-for-the-next-iteration))?
3. How does physical activity change insulin sensitivity and the glucose-lowering effect of an injected bolus in type 1 diabetes? This part feeds the Level F model ([spec 6.4](../spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only)) and is handed to the model epic. The owner's observation [D388](../journal.md) (`observation`, 2026-12-20) is that activity raises insulin sensitivity, and that strong activity after an injection raises it several times.

Which Health Connect records an Android adapter can read, and how, is part of question 1.

## Date

2026-12-20

## Sources

Primary sources (read in full unless stated):

1. Riddell MC et al. Exercise management in type 1 diabetes: a consensus statement. *Lancet Diabetes Endocrinol* 2017;5:377–390. doi:10.1016/S2213-8587(17)30014-1 (author manuscript).
2. Moser O et al. Glucose management for exercise using CGM and isCGM in type 1 diabetes: EASD/ISPAD position statement. *Diabetologia* 2020;63:2501–2520. doi:10.1007/s00125-020-05263-9 (tables not read).
3. Adolfsson P et al. ISPAD Clinical Practice Consensus Guidelines 2022: Exercise in children and adolescents with diabetes. *Pediatr Diabetes* 2022;23:1341–1372. doi:10.1111/pedi.13452 (key points only).
4. McMahon SK et al. Glucose requirements to maintain euglycemia after moderate-intensity afternoon exercise in adolescents with T1D are increased in a biphasic manner. *J Clin Endocrinol Metab* 2007;92:963–968. doi:10.1210/jc.2006-2263 (abstract).
5. Mikines KJ et al. Effect of physical exercise on sensitivity and responsiveness to insulin in humans. *Am J Physiol* 1988;254:E248–E259. doi:10.1152/ajpendo.1988.254.3.E248 (abstract; healthy men).
6. Koivisto VA, Felig P. Effects of leg exercise on insulin absorption in diabetic patients. *N Engl J Med* 1978;298:79–83. doi:10.1056/NEJM197801122980205 (abstract).
7. Frid A et al. Hypoglycemia risk during exercise after intramuscular injection of insulin in thigh in IDDM. *Diabetes Care* 1990;13:473–477. doi:10.2337/diacare.13.5.473 (abstract).
8. Mallad A et al. Exercise effects on postprandial glucose metabolism in T1D: a triple-tracer approach. *Am J Physiol Endocrinol Metab* 2015. doi:10.1152/ajpendo.00014.2015 (abstract).
9. Riddell MC et al. Acute glycemic effects of different types of structured exercise sessions in T1D: T1DEXI. *Diabetes Care* 2023;46:704–713. doi:10.2337/dc22-1721 (abstract).
10. Dhaliwal M et al. Variation in hypoglycemia risk during real-world physical activity in adults with T1D: T1DEXI. *Diabetes Technol Ther* 2026;28:428–443. doi:10.1177/15209156251400209 (abstract).
11. Pemberton JS et al. Duration of physical activity required to ameliorate hyperglycemia without causing hypoglycemia in T1D. *Diabetes Res Clin Pract* 2025;220:111981. doi:10.1016/j.diabres.2024.111981; and Pemberton JS et al. Glucose-lowering effects of physical activity in T1D: causal modelling and matched pairs. *Diabet Med* 2025;42:e70146. doi:10.1111/dme.70146 (abstracts).
12. Turner LV et al. Daily step count classifications and CGM metrics in adults with T1D (T1DEXI). *Diabetologia* 2024;67:1009–1022. doi:10.1007/s00125-024-06127-2 (abstract).
13. Breton MD. Physical activity — the major unaccounted impediment to closed loop control. *J Diabetes Sci Technol* 2008;2:169–174. doi:10.1177/193229680800200127; Hobbs N et al. Improving glucose prediction accuracy in physically active adolescents with T1D. *J Diabetes Sci Technol* 2019;13:718–727. doi:10.1177/1932296818820550 (abstracts).
14. Tudor-Locke C et al. Walking cadence and intensity in 21–40 year olds: CADENCE-Adults. *Int J Behav Nutr Phys Act* 2019;16:8. doi:10.1186/s12966-019-0769-6; McAvoy CR et al. Cadence and relative intensity in 61–85 year olds. *Int J Behav Nutr Phys Act* 2023;20:141. doi:10.1186/s12966-023-01543-w.
15. Android Developers, Health Connect documentation, read 2026-12-20: releases (`androidx.health.connect:connect-client`), data types, read data, aggregate data, sync data, get started, and the `ExerciseSessionRecord` reference.

Owner data and comparison (read-only, at the owner's request, [D387](../journal.md); nothing copied into the repository):

16. The owner's diapilot backup database of 2026-12-15 (about 162 days). Tables used: per-minute heart rate, step intervals with their source package, the per-minute CGM stream, pen doses, meals and annotations. Only aggregated results appear below.
17. diapilot's model work in the owner's local folder: its activity model design and findings documents, its activity detector and step-stream code, its hybrid engine's activity exposure, the statistical audits and several analysis rounds. It is used only as a comparison, never as the source of a formula or default.

## Findings

### Insulin sensitivity and the glucose-lowering effect of activity

- **Two mechanisms.** Working muscle takes up glucose without insulin; in people without diabetes contraction raises muscle glucose uptake up to 50-fold (source 1, `research`). After exercise, insulin sensitivity stays raised for up to 24–48 h (source 1, `research`). In healthy men the clamp parameters improved by roughly 15–40 %, and the effect lasted 48 h but not 5 days (source 5, `research`; not T1D-specific).
- **Time course.** Hypoglycaemia risk is raised during, shortly after and for at least 24 h after exercise (sources 1, 3, `research`), typically 6–15 h after it (source 2, `research`). After afternoon exercise the extra glucose need is biphasic: during and just after exercise, then again 7–11 h later (source 4, `research`, adolescents, IV insulin).
- **By type.** Continuous aerobic exercise lowers glucose most; interval exercise less; resistance exercise least, and brief intense efforts often raise glucose through counter-regulatory hormones (sources 1, 2, `research`). In 497 adults the mean change during a session was −18, −14 and −9 mg/dL for aerobic, interval and resistance sessions, with standard deviations of 32–39 mg/dL (source 9, `research`): one person's single session is poorly predicted by the mean. Longer sessions, a lower or falling starting glucose and more insulin on board give larger drops (sources 10, 11, `research`).
- **After a bolus.** In T1D the injected insulin cannot be lowered once activity starts, and circulating insulin can even rise during exercise from the subcutaneous depot (sources 1, 8, `research`). Leg exercise right after a leg injection raised absorption by 135 % in the first 10 min and 50 % at 60 min, while arm and abdominal sites were not sped up (source 6, `research`, regular insulin). A subcutaneous thigh site rose a non-significant 45 %, an intramuscular one about 2.5× (source 7, `research`). Consensus bolus reductions of 25–75 % for exercise within 90 min of a meal (source 1) are cited here only as the size of the effect; the app never turns them into a dose ([AGENTS.md](../../AGENTS.md#hard-domain--safety-rules-t1d)).
- **The owner's observation.** "Several times stronger" fits the total glucose-lowering effect of strong activity while a recent bolus is active: insulin-independent uptake, insulin that cannot be withdrawn and faster absorption from a working limb add up (sources 1, 6, 8, `research`). It does not fit insulin sensitivity alone, which rises by tens of percent (source 5), nor faster absorption from the abdomen (source 6). No source gives a single multiplier.
- **The owner's data.** Correction boluses almost never fell inside activity: in the 3 h after strict corrections there was 1 high-step and 14 low-step case, so the drop per unit cannot be compared. Boluses with meals before more steps were about 40 % smaller for about 20 % fewer carbs with a similar 3-h result, which may be higher sensitivity or doses already cut before planned activity. One logged 150-min walk right after a bolus fell to about 3 mmol/L within 2 h, a single case that fits the observation. Next-night lows showed no relation to daytime steps. The observation is neither confirmed nor refuted by this data.
- **Comparison: diapilot.** Across all its analysis rounds the activity effect on glucose or insulin sensitivity was found not identifiable from passive steps and heart rate. An early correlation between steps and ISF disappeared once time of day was controlled for, and the shipped model has every activity term switched off. It read steps and heart rate but no exercise sessions, and its step totals were doubled until it kept a single step source.

### Chart metric and scale (question 1)

- **What studies use.** T1D exercise models and prediction studies take exercise intensity from heart rate (source 13, `research`). Step cadence maps to intensity: about 100 steps/min is moderate and about 130 steps/min vigorous in adults (source 14, `research`). Daily step totals did not separate time in range between people (source 12, `research`). No T1D glucose model found uses active kilocalories.
- **What the owner's devices provide.** The watch delivered one heart rate sample per minute for about 91 % of minutes over 162 days; steps came in 10-minute buckets from the watch and in finer intervals from the phone, and the two overlapped on 105 days, so summing raw step records double-counts.
- **Health Connect.** `HeartRateRecord` (series of time and bpm), `StepsRecord` (interval counts), `ExerciseSessionRecord` (interval, `exerciseType`, title and notes) and others, each with start/end times, zone offsets and `metadata` (`id`, `dataOrigin.packageName`, `clientRecordId`). Cumulative types are read with `aggregateGroupByDuration`, which de-duplicates by the user's app priority. Default history is 30 days before the first grant; older data needs `READ_HEALTH_DATA_HISTORY`, background reads need `READ_HEALTH_DATA_IN_BACKGROUND`, and change tokens expire within 30 days. The latest stable library is 1.1.0 (compileSdk 36, AGP ≥ 8.9.1); exertion (RPE) on sessions exists only in the alpha.

### Manual record fields (question 2)

- The large real-world study logged time, duration, type and self-rated intensity for each session (source 9, `research`; the intensity scale's levels were not confirmed). Type and duration change the size and direction of the response (sources 1, 9, 10). A three-level self-rating (light, moderate, vigorous) matches the cadence and heart rate anchors of source 14; Borg RPE is optional there.
- Glucose at start, trend, insulin on board and time since the last bolus are derivable from other records and are not typed in (sources 10, 11).
- Comparison: diapilot stored a manual activity as a note of type and duration with the start time, with no intensity; its planned-activity What-if had a three-step intensity.

### Sleep from Health Connect (added 2026-12-20, owner request D356)

`SleepSessionRecord` (permission `READ_SLEEP`) gives a session with start, end and optional stages (awake, light, deep, REM, generic sleeping, out of bed); stage detail comes only from wrist or ring devices. Evidence on glucose, all in type 1 diabetes, citations opened and checked on 2026-12-20 (Europe PMC, PMC, Crossref; the PubMed and publisher pages were not reachable):

- **`research`, small:** Donga E et al. Partial sleep restriction decreases insulin sensitivity in type 1 diabetes. *Diabetes Care* 2010;33(7):1573–1577. doi:10.2337/dc09-2317. Crossover, 7 adults on insulin pumps, one night of 4 h versus a normal night, hyperinsulinaemic euglycaemic clamp: glucose disposal fell from 25.5 to 22.0 µmol/kg lean mass/min (about 14%, P=0.04); glucose infusion rate fell about 21%. One night, laboratory clamp, not free-living.
- **`research`, small, observational:** Brandt R et al. Sleep quality and glycaemic variability in a real-life setting in adults with type 1 diabetes. *Diabetologia* 2021;64:2159–2169. doi:10.1007/s00125-021-05500-9. 20 adults, 170 nights, sleep measured at home; poor-sleep nights had higher overnight glucose variability (SD and CV), and no association with time in, above or below range.
- **`research`, small, observational:** Griggs S et al. Variations in sleep characteristics and glucose regulation in young adults with type 1 diabetes. *J Clin Endocrinol Metab* 2022;107:e1085–e1095. doi:10.1210/clinem/dgab771. 42 young adults, 7 days of actigraphy and CGM; lower sleep efficiency linked to higher within-person glucose variability, and higher variability linked to poorer sleep. The next-day wording of the lag was not verified.
- Stage-specific effects on glucose in type 1 diabetes were not found. The chart therefore shows sleep as data only; stages are drawn because the source provides them, not because an effect is claimed.
- Not recommended now (open research item, no type 1 glucose source found or sparse and device-specific data): resting heart rate (only a long-term HbA1c link: Paterson AD et al., *Diabetes Care* 2007;30:2107–2112, doi:10.2337/dc06-1441), heart rate variability, active calories, oxygen saturation, respiratory rate, temperature, weight.

## Recommendation

1. **Chart line (spec 10.6):** heart rate in bpm, one point per minute (the source's samples averaged per minute), drawn in its own band below the glucose plot on a fixed 40–180 bpm scale, with a gap where samples are missing for more than 5 minutes. When a window has no heart rate, the band shows steps per minute instead, on a fixed 0–160 steps/min scale. Exercise sessions (from Health Connect or entered manually) are drawn as spans behind the band. No zones, no interpretation, no switchable layer for now: Level A display only.
2. **Storage:** two kinds of records. Samples (heart rate per minute, steps per minute bucket) with provenance, and sessions (type, start, end, optional intensity, optional note) shared by Health Connect and manual entry. Steps are stored from Health Connect's per-minute aggregate, never by summing raw records from several origins.
3. **Manual record (spec 10.11):** start time with UTC offset, duration in minutes, type (walking, running, cycling, swimming, strength, interval training, other), optional intensity (light, moderate, vigorous) and an optional note; provenance `manual`. Derived glucose context is not stored and not shown in Level A.
4. **Insulin sensitivity (to the model epic, Level F):** no default multiplier of ISF or insulin action from activity. The evidence supports a raised glucose-lowering effect during activity with insulin on board (strongest for a working-limb site) and a raised sensitivity lasting up to 24–48 h with delayed lows 6–15 h later, but gives no single number, and neither the owner's data nor diapilot could identify one. Any activity term in the model stays a `hypothesis` until backtested on ddiary's own session records linked to doses and injection sites.

5. **Sleep (D356):** read `SleepSessionRecord` sessions with stages when present, store them like activity sessions with provenance, and draw them as a data-only strip under the activity band; no scores, no effect or insight text. The link to insulin sensitivity is `research` with small studies; any model use would be a separate decision for the model epic.

## Confidence and caveats

- Several clinical sources were read only as abstracts or key points; the ADA 2016 position statement could not be fetched and is not cited. Insulin-absorption studies are small and used regular insulin; the 50-fold and clamp figures are from people without diabetes.
- The owner-data analysis is exploratory: doses chosen with planned activity in mind, missing carb logs, time of day and stress-raised heart rate all confound it; local time was assumed because the backup stores no UTC offset.
- The 40–180 bpm and 0–160 steps/min scales are display choices covering the owner's observed range (heart rate 43–163 bpm), not clinical thresholds.
- The sleep studies have 7, 20 and 42 participants; none shows a stage-specific effect, and consumer-wearable sleep staging is not validated against polysomnography in these sources.
- Health Connect versions and permissions change; check the release page again when the adapter is built.

## Used by

- [spec 3.5](../spec.md#35-physical-activity-level-a) and [spec 10](../spec.md#10-open-questions-for-the-next-iteration) (questions 6 and 11)
- [docs/epics.md "Later: Activity"](../epics.md#later-activity)
