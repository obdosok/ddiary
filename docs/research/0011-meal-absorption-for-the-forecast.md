# 0011 — Meal Absorption for the Forecast Rise

## Question

How should the Level F forecast ([spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)) shape the glucose rise of a meal? Specifically: carbohydrate amplitude and timing; the effect of fat and protein (the kcal-based gastric emptying queue and "carb sieve" of [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only)); texture and meal duration ([open question 10.10](../spec.md#10-open-questions-for-the-next-iteration)); and whether a glycaemic index per food may be asked from the LLM (food text only, [spec 7.4](../spec.md#74-safety-privacy-and-resilience-level-a)). Nothing here is dosing advice; the forecast is visual only.

## Date

2026-12-20

## Sources

Primary sources first, then the owner's data, then the owner's earlier app as a comparison only ([D225](../journal.md), [D387](../journal.md)). All web sources accessed 2026-12-20; "abstract" means only the abstract was read.

1. Hovorka R et al. Nonlinear model predictive control of glucose concentration in subjects with type 1 diabetes. Physiol Meas 2004;25:905. https://doi.org/10.1088/0967-3334/25/4/010
2. Gillis R et al. Glucose estimation and prediction through meal responses using ambulatory subject data. J Diabetes Sci Technol 2007;1:825. https://pmc.ncbi.nlm.nih.gov/articles/PMC2769674
3. Dalla Man C, Raimondo DM, Rizza RA, Cobelli C. GIM, simulation software of meal glucose–insulin model. J Diabetes Sci Technol 2007;1:323. https://pmc.ncbi.nlm.nih.gov/articles/PMC2769591
4. Elleri D et al. Absorption patterns of meals containing complex carbohydrates in type 1 diabetes. Diabetologia 2013;56:1108. https://link.springer.com/article/10.1007/s00125-013-2852-x (abstract)
5. Bell KJ et al. Impact of fat, protein, and glycemic index on postprandial glucose control in type 1 diabetes. Diabetes Care 2015;38:1008. https://pubmed.ncbi.nlm.nih.gov/25998293/ (abstract)
6. Smart CEM et al. Both dietary protein and fat increase postprandial glucose excursions in children with type 1 diabetes, and the effect is additive. Diabetes Care 2013;36:3897. https://pmc.ncbi.nlm.nih.gov/articles/PMC3836096
7. Wolpert HA et al. Dietary fat acutely increases glucose concentrations and insulin requirements in patients with type 1 diabetes. Diabetes Care 2013;36:810. https://pmc.ncbi.nlm.nih.gov/articles/PMC3609492
8. Paterson MA et al. Influence of dietary protein on postprandial blood glucose levels in individuals with type 1 diabetes. Diabet Med 2016;33:592. https://pmc.ncbi.nlm.nih.gov/articles/PMC5064639 ; Paterson MA et al. Increasing the protein quantity in a meal results in dose-dependent effects. Diabet Med 2017;34:851. https://doi.org/10.1111/dme.13347 (abstract)
9. Lodefalk M, Åman J, Bang P. Effects of fat supplementation on glycaemic response and gastric emptying in adolescents with type 1 diabetes. Diabet Med 2008;25:1030. https://pubmed.ncbi.nlm.nih.gov/19183308/ (abstract)
10. Pańkowska E, Błazik M. Bolus calculator with nutrition database software. J Diabetes Sci Technol 2010;4:571. https://pmc.ncbi.nlm.nih.gov/articles/PMC2901033
11. Hunt JN, Stubbs DF. The volume and energy content of meals as determinants of gastric emptying. J Physiol 1975;245:209. https://pmc.ncbi.nlm.nih.gov/articles/PMC1330851
12. Calbet JA, MacLean DA. Role of caloric content on gastric emptying in humans. J Physiol 1997;498:553. https://pmc.ncbi.nlm.nih.gov/articles/PMC1159224
13. Brener W, Hendrix TR, McHugh PR. Regulation of the gastric emptying of glucose. Gastroenterology 1983;85:76. https://pubmed.ncbi.nlm.nih.gov/6852463/ (figure via citing literature)
14. Horowitz M et al. Relationship between oral glucose tolerance and gastric emptying in normal healthy subjects. Diabetologia 1993;36:857. https://doi.org/10.1007/BF00400362
15. Siegel JA et al. Biphasic nature of gastric emptying. Gut 1988;29:85. https://pmc.ncbi.nlm.nih.gov/articles/PMC1433265
16. Bharucha AE et al. Relationship between clinical features and gastric emptying disturbances in diabetes mellitus. Clin Endocrinol 2009;70:415. https://pmc.ncbi.nlm.nih.gov/articles/PMC3899345
17. Saito Y et al. Eating fast has a significant impact on glycemic excursion in healthy women. Nutrients 2020;12:2767. https://pmc.ncbi.nlm.nih.gov/articles/PMC7551722
18. Dodd H et al. Calculating meal glycemic index by using measured and published food values compared with directly measured meal glycemic index. Am J Clin Nutr 2011;94:992. https://pubmed.ncbi.nlm.nih.gov/21831990/
19. Zagaroli L et al. Accuracy of ChatGPT, Gemini, Claude and DeepSeek in carbohydrate counting. Diabetes Obes Metab 2026;28:5627. https://pubmed.ncbi.nlm.nih.gov/41969183/
20. Hua A et al. NutriBench: evaluating large language models on nutrition estimation from meal descriptions. arXiv 2407.12843. https://arxiv.org/abs/2407.12843
21. Fraser RJ et al. Hyperglycaemia slows gastric emptying in type 1 diabetes. Diabetologia 1990;33:675. https://doi.org/10.1007/BF00400569
22. Desai A et al. Reproducibility of gastric emptying assessed with scintigraphy. Neurogastroenterol Motil 2018;30:e13365. https://pmc.ncbi.nlm.nih.gov/articles/PMC6160344
23. The owner's diapilot backup database (2026-07-06 to 2026-12-15), read at the owner's request ([D387](../journal.md)); only aggregates appear here, no rows or values.
24. The owner's earlier private app diapilot (model code, specs and design history), read as a comparison only; nothing is copied.

## Findings

### Primary sources

**Carbohydrate amplitude and timing `research`.**
- Population meal models describe gut absorption as a delayed curve: Hovorka's two-compartment chain peaks at about 40 minutes in common use [1][2]; Dalla Man's model makes gastric emptying fast, then slower, then fast again [3].
- Measured in T1D with tracers (121 g carbohydrate), 25/50/75 % of meal glucose appeared by about 56/100/153 minutes for a high-glycaemic-load meal and by about 88/175/270 minutes for a low-glycaemic-load meal with more fat and protein; the fast meal's peak appearance was about 50 % higher [4]. One fixed absorption time cannot describe both meals.
- The amplitude per gram is the model epic's `K_carb` ([spec 6.3](../spec.md#63-carbohydrate-impact-factor-effect-of-1-g-of-carbs-on-blood-glucose-level-f-full-only)); a no-disposal bound from the distribution volume only caps it, and the personal value comes from the owner's data (research 0010).

**Fat and protein `research`.**
- Fat and protein add a late rise: with fixed insulin and 30 g carbohydrate, about 35 g protein added 2.4 mmol/L at 3 hours, about 31 g fat 1.8 mmol/L at 3.5 hours, and both together 4.2 mmol/L at 3 hours and 5.4 mmol/L at 5 hours, additively [6]. A high-fat dinner (60 g against 10 g fat) about doubled the glucose area above 120 mg/dL and needed insulin 5–10 hours later [7]. Protein lowers glucose early (30–120 minutes) and raises it from about 150–300 minutes, clearly from about 75 g alone [8]. A review confirms mainly late effects and sometimes lower early glucose [5].
- Fat slows gastric emptying and so the carbohydrate appearance [9].
- The fat-protein unit rule (100 kcal of fat and protein = 1 unit; 1/2/3/≥4 units map to 3/4/5/8 hours) is an expert dosing algorithm, not a measurement of absorption [10].

**Gastric emptying as an energy queue: partly supported.**
- Gastric energy delivery is regulated: denser meals empty more slowly in volume but deliver more energy per minute [11]. For liquid glucose the steady rate is about 2–3 kcal/minute (120–180 kcal/hour) after a faster early phase [12][13] `research`.
- The rate is not constant: early delivery rose linearly with energy density, from about 3.2 kcal/minute for dilute glucose to about 8 kcal/minute for dense milk protein (70 kg) [12]. No study validates a constant kcal/hour queue for solid mixed meals; that use is `hypothesis`.
- "Carb sieve" is not a concept in the literature; its nearest published relatives are the regulated duodenal energy rate [11][12] and Dalla Man's saturating emptying [3]. It stays `hypothesis`.

**Texture and meal duration.**
- Liquids empty with almost no lag (about 3 minutes for a glucose drink) [14]; solids show a lag of about 30–60 minutes before roughly linear emptying [15]; a standard 300 kcal mixed meal is about 40–76 % emptied at 2 hours and 84–98 % at 4 hours [16] `research`.
- Eating in 10 instead of 20 minutes raised the peak in healthy women [17]; no T1D trial was found, so the effect of meal duration in T1D stays `hypothesis`.

**Glycaemic index and the LLM.**
- A glycaemic index calculated from the component foods overestimated the measured meal value by 22–50 % [18] `research`; in T1D the glycaemic-load difference is confounded with fat and protein [4].
- LLMs estimate carbohydrate grams from meal text with moderate accuracy (one study met a ±5 % equivalence on 124 meals; the best benchmark model was within 7.5 g in 67 % of queries) [19][20]; no study validates an LLM-estimated glycaemic index or absorption speed.

**Variability `research`.** Delayed emptying is reported in 30–50 % of people with long-standing T1D and rapid emptying in some [16]; high glucose (16–20 mmol/L) slows emptying [21]; a person's half-emptying time varies by about 20 % day to day [22]. The forecast band has to widen with this.

### The owner's data (lead analysis of owner data, not an owner observation)

From about 160 days with about 85 % CGM coverage and 734 meals (96 % with fat and protein, mostly estimated) [23]:
- 56 isolated meals (no other meal within 4 hours, flat glucose before) peaked at a median of 105 minutes (interquartile range 70–170) with half of the rise by about 55 minutes, close to the high-glycaemic-load timing in [4] although most of them had two or more fat-protein units.
- Meal timestamps run early or the bolus comes after eating starts: the median bolus was 28 minutes after the logged meal time. A backtest needs a fitted meal-start offset.
- A late fat-protein rise is mostly hidden by later correction boluses (81 % of high fat-protein meals had one); in the few meals without one (n = 6–8) glucose stayed flat or rose from 2 to 5 hours, with a second peak in most. This is consistent with [6][7] at low confidence.
- Texture and duration are too sparsely recorded to test (liquid meals n = 2–3).

- **Owner observation** (`observation`, [D330](../journal.md)): with a slow meal (e.g. 80 g carbohydrate of buckwheat with fatty chicken and salad) insulin given at once outpaces the carbohydrates and leads to a hypo after about 40 minutes; the forecast must be able to show this dip from the speed class and the insulin curve.

### Comparison: the owner's earlier app (diapilot)

Described, not copied [24]:
- It separates amplitude (one constant rise per gram) from timing (a mixture of piecewise-linear appearance curves for fast, medium and slow carbohydrate) and uses a dish's own measured curve once it has three clean episodes; that per-dish curve did better than the mixture.
- It tested and rejected a fat-protein amplitude term (the rise per carbohydrate gram did not grow with fat and protein in its data) and models fat only through a shared kcal queue (documented and measured at 120 kcal/h; the shipped code constant was later raised to 180, where it barely binds) with a carbohydrate sieve; a fitted fat-delay slope was retired because it counted the queue twice.
- Its texture modifiers and the glycaemic index come from the LLM; its own audit says the glycaemic index should not drive timing, and on dishes not seen before its speed ranking was within noise.
- Its fitted medium curve is about twice as fast as the measured high-glycaemic-load appearance in [4], probably compensating a fixed insulin curve. Its history agrees with the owner-data finding that later boluses hide slow meals.

- **Measured onset lags on the owner's history** (`observation (owner data, earlier app's analysis, read 2026-12-21)`, relayed by the program lead from its code and notes):
  - **Global note-to-rise lag:** 16 min (median 16 at n = 62; 13–15 at n = 101–114; MAE lowest at 16).
  - **Per food, medians:** dextrose 17, chips 12, smoothie 19, ice cream 27, beer 32, hummus 40 min.
  - **Wide spread within a dish:** beer 9–47, ice cream 9–51 min.
  - **Different scale from our lag:** the estimator runs from the logged note to the detected CGM rise, not to the start of gut appearance. It mixes in consumption duration (a beer drunk over an hour is no impulse) and CGM delay, and the app's own deconvolution gave 21 min instead.
  - **No better split:** its own split of lag by speed class did not hold (FAST 18 below MED 31) and was retired.
  - **Against Behavior 12:** the ordering contradicts the texture lags of [spec 0011](../specs/0011-model.md) Behavior 12 (LIQUID 3, SOLID 30): beer is slow here and chips fast. T08.31 compares the two on one scale.
- **The earlier app's shipped food model** (`observation`, from its food-model documentation and audit [24], read 2026-12-21; fitted values are on the owner's data):
  - **Caloric queue:**
    - The effective carb rate is carbs × 120 / meal kcal, with kcal = 4·carbs + 4·protein + 9·fat. 120 kcal/h is 30 g/h × 4, so a pure-carb meal is unchanged to the digit, while fat narrows the pipe for the same carbs.
    - Its design rules:
      - the queue is shared by the whole meal cluster, one stomach rather than a pipe per dish;
      - it limits arrival but never produces it, so arrival cannot exceed the dish's own curve;
      - capacity does not accumulate, so a late portion is not flushed out because the stomach was idle.
    - Measured binding: breakfast +34 min, pizza +82, carbonara +68, two meals joined +266; the earlier gram queue bound none.
    - The rate itself is a physiological prior that the data do not determine: Spearman holds at 0.50–0.52 from 60 to 200 kcal/h. The fitted part is the sieving.
    - **The binding figures above were measured at 120.** The code constant was later raised to 180, where the identity is gone (a pure-carb meal passes 45 g/h). By the app's own comment, 180 is where the queue stops binding: 180, 250, 300 and 400 kcal/h give the same curve to four decimals, while 60 gives a clearly different one (4.837 against 2.949).
  - **Sieving 0.65:** sieving is how far carbs leave ahead of fat (the water phase passes the pylorus first). At 0, carbs arrive pro rata with calories; at 1, carbs come first. It was fitted on two independent scales:

    | Sieving | Late share | rho |
    | :--- | :--- | :--- |
    | 0.00 | 67 % | +0.53 |
    | 0.65 | 22 % | +0.52 |
    | 1.00 | 19 % | +0.48 |

    Late share is the share of meals the model still "delivers" carbs to after the excursion is over; rho is Spearman against the corpus's time to peak. Carbohydrate arriving with nothing opposing it cannot coincide with a fall.
  - **Texture is a small modifier there:** liquid −5 min ×0.82, purée −2 ×0.92, soft +1 ×1.00, mixed +3 ×1.05, solid +5 ×1.10, unknown 0 ×1.00. That is a 10 min spread, against 27 min across our lags (3 / 10 / 30).
  - **Most of the timing is on the macro axis:** gastric slowing = 0.35·fat + 0.45·fibre + 0.08·protein min per gram (capped at 40), plus a tail of 2.0·fat + 2.0·fibre + 1.2·protein (capped at 180). Fibre has no role in our rule.
  - **Double count:**
    - A fat-to-peak slope of +17 min per 10 g was measured while the gram queue bound nothing, so it already held fat's delay, and running it with a queue counts that physiology twice.
    - The app resolved this through sieving and keeps the slope for the peak and the sieving for the tail. Its audit still flags a residual fat term in both.
    - Our $S$ is the analogue of that slope, so T08.32 must remove or cut $S$ for the queue variant.
  - **Two of its audited defects that we do not share:**
    - its fat slowing enters the start with weight 1.0 but the peak with 0.35, so fattier meals rise more steeply (our $S$ scales $\tau$ uniformly, stretching and flattening together);
    - it slows slow carbs more with fat than fast ones. The audit's verdict is that the pylorus does not sort by carb speed: liquid passes ahead of solid, which is a property of form and, in a queue, of sieving.
  - **No GI axis:** GI is the area under a 2 h curve in people with an intact insulin response. It measures response size, so using it for timing confuses amplitude with timing; its GI-sourced entries carry confidence 0.30, below its 0.45 threshold. This is why ddiary adds no GI input.
  - **Gaps it names:**
    - alcohol has a flag that touches no curve (as [D399](../journal.md));
    - gastroparesis after twenty years of diabetes would devalue any fixed prior. A contrast exists in the owner's data: smoothie peak 45 against breakfast 120 min. If his emptying is slowed, every number in Behavior 12 is calibrated on a stomach he no longer has.
  - **Our Behavior 12 sits at sieving 0 with no queue:** $S$ stretches all of a meal's carbs with its fat and protein, and the two published anchors [4] are single meals that cannot see the late-share problem. T08.31 measures it on ddiary's data, and T08.32 tests the queue.
  - **Its assignment lesson:** with meals in sequence the trouble was assignment, with one bolus stamped on two meals and one meal detected twice. A window answers who is nearby, not whose it is. This applies to the queue's cluster rule and to the T08.28 window fit.
- **Meal duration, a known missing input:** a beer drunk over an hour is no impulse at the meal time, which is the earlier app's leading explanation for the lag spread. ddiary already logs a coarse `MealDuration` (at once, about 15, about 30, over 45 min), but Behavior 12 does not read it yet.
- **Where texture comes from there:** a small curated table of food concepts (stable ids, Russian aliases, a coarse speed class and LOW/MED/HIGH fat, protein and fibre), pooling what it learns per id. Unmapped food falls back to a generic macro bucket. This is close to the T08.30 library column, and the fallback matches ours.

### Conclusions for ddiary (lead decision, [D324](../journal.md))

1. **Amplitude** comes only from carbohydrate grams and the model's `K_carb`; no separate fat or protein amplitude term by default.
2. **Timing** (superseded by the target model below; its last sentence, a dish's own curve, is withdrawn by [D439](../journal.md) as per-meal timing): a carbohydrate appearance curve with a per-meal speed class. The defaults are the measured T1D curves of [4] (fast: half by about 100 minutes; slow: half by about 175 minutes) `research`; a meal with at least two fat-protein units (100 kcal of fat and protein each) uses the slow class `hypothesis`, to be checked by the backtest. A dish's own curve replaces the class once it has enough clean episodes (T09.1 backtest).
3. **Late fat-protein effect** and the **kcal queue with carb sieve** of spec 6.5 are optional experimental engine variants (`hypothesis`), compared in the backtest, never default parameters until the backtest and the owner approve. The spec 6.5 population default for liquid carbohydrate is 120–180 kcal/hour `research`.
4. **Texture:** liquids faster and solids with a lag is supported by research; the size of the shift for the owner's meals is not. Duration stays `hypothesis`. Both enter only as backtested modifiers (open question 10.10 stays open until T09.1). Owner decision ([D330](../journal.md)): the direction is `research`, the size stays `hypothesis`, and the model uses texture only after the T09.1 backtest.
5. **No glycaemic index from the LLM:** not pursued, because mixed-meal values are biased and no LLM estimate is validated; the threat model is unchanged. Speed class comes from the logged macros and texture.
6. **Backtest needs** (T09.1): an insulin-activity model so meal effects are not confounded by boluses; all meals, not only isolated ones; a fitted meal-start offset; forecast error at 30–300 minutes split by fat-protein units and texture; a held-out period. The band widens for slow meals and for meals eaten when glucose is high [21][22].

### Owner decisions of 2026-12-21 ([D397](../journal.md)–[D401](../journal.md))

These supersede conclusions 2 and 4 for the default timing.

1. **Texture plus a smooth shift:**
   - Timing comes from each component's texture (gastric stage) and the share of its carbs that are free sugars (digestion stage).
   - The whole meal's fat and protein kcal shift it smoothly, with no threshold.
   - Component curves sum.
   - Texture is the state the food reaches the stomach in.
2. **Amplitude is carbs only:** all carbohydrate counts equally, with no fructose or sugar-type term ([D400](../journal.md)).
3. **Evidence:**
   - The direction of both stages is `research`: liquids empty with about 3 min lag and solids with 30–60 min [14][15]; free sugars need no digestion.
   - Every size is `hypothesis`: the lags, stage times, shift and saturation in [spec 0011](../specs/0011-model.md) Behavior 12.
4. **Unknown is never assumed:** with no texture, only the macro shift applies.
5. **The shared gastric queue** for meals in sequence is the intended model ([D398](../journal.md)); summed curves are the interim version. The backtest compares them, with "buckwheat, then ice cream 30 min later" required.
6. **Alcohol** is not modelled ([D399](../journal.md)).
7. **Known limit:** texture is on a handful of the owner's meals and the sugars share on none, so these values stay unvalidated until both are logged.

### The target model: fits and owner decisions (T08.32, [D406](../journal.md)–[D407](../journal.md), [D437](../journal.md)–[D439](../journal.md))

This is the lead's simulation of candidate designs: 0.5 min steps, synthetic inputs only, and for [4] an assumed fat and protein (f = 60–150 kcal for the fast meal and 300–400 for the slower one), since only the abstract is reachable. The design and its coefficient table are in [spec 0011](../specs/0011-model.md) Behavior 14.

1. **Behavior 12 has no amount term** (owner, D406): 20 g and 100 g of the same food get the same timing.
2. **Constants do not carry across regimes.** Four defects came from one mistake: a correct mechanism applied outside the range it was measured in. Each coefficient now records that range.
   - the 30 min solid lag of [15] was applied to plasma appearance;
   - sieving 0.65 from a metered pipe was moved into an unmetered bypass;
   - 120 kcal/h was read across from the regime where 180 was measured;
   - a fat brake fitted near fat share 0.2 was applied at 0.48.
3. **Pool alone (δ = 0):** at 120 kcal/h with a 30 min lag, the [4] meals come out at 201 and 262 min against 100 and 175, and no single rate fits both. With the lag free the best fit is 170 kcal/h at lag 0 (RMS 21 min), but that empties a 300 kcal meal by 106 min, against [16].
4. **A dissolved fraction reconciles [4] and [16]:** at 120 kcal/h and lag 30, a fraction of the carbs leaving ahead in a liquid phase metered at 180 kcal/h fits [4]. The fraction was first set by texture only, because sugars share already charges digestion in the gut stage. The owner then added a sugars-share ramp with its floor at the texture value, so starch is not charged twice (spec 0011 Behavior 14).
5. **Fat brake ([D438](../journal.md), `observation`):** a whole-stomach brake fitted on [4] (k ≈ 3.5) emptied a 767 kcal fatty dinner over about 12 h. On the owner's 115 isolated meals (a separate lead analysis of his database; aggregates only), timing did not respond to fat between fat shares 0.29 and 0.63, where 102 meals sit, and the fitted slope was negative. Only 6 meals sit below 0.29 and none below 0.20, so a large brake is excluded but a small one cannot be told from none. The brake is removed. Without it the dissolved fraction refits to 0.35 (0.3–0.4) at an RMS of about 23 min.
6. **Rescue:** a liquid phase with a fixed 10 min half-time had no amount term and put dextrose at 10 min, while one fitted to [4] at 60 min made rescue slowest. A rate (180 kcal/h) with a 10 min gut floor gives 15 g dextrose about 18 min, inside the clinical 15–20 min.
7. **Unknown defaults point one way** ([D405](../journal.md)): an unknown sugars share counts as 0. An unknown texture counts as not liquid, which is what an ordinary cooked meal is, so capturing texture never slows a meal.
8. **The backtest comes before the coefficients** ([D437](../journal.md)): the rates, lag and fraction are fitted on the owner's data only where insulin is deconvolved (T08.34), because a sensor curve is glucose net of insulin and liver output. The owner later dropped the backtest (2026-12-21) and judges plausibility himself on everyday meals, so the coefficients stay priors.

## Confidence and caveats

- Most fat-protein trials used fixed insulin and few meal types, often in children; several sources were read at abstract level; the original parameter tables of [1] and [3] were not re-read.
- The owner's data is observational and confounded by insulin; macros are mostly estimates; isolated meals are 8 % of all meals; the CGM lags blood glucose by about 5–10 minutes.
- The diapilot comparison relies mainly on its newest folders; older versions were skimmed.

## Used by

- [spec 6.5](../spec.md#65-gastric-emptying-rate-and-carb-sieve-level-f-full-only), [spec 10.10](../spec.md#10-open-questions-for-the-next-iteration)
- [T09.1](../tasks/C09/T09.1-forecast-engine-contract-and-backtesting.md), [T09.2](../tasks/C09/T09.2-forecast-baseline-engine-and-inertia.md), [T08.29](../tasks/C08/T08.29-meal-absorption-texture-sugars.md)
