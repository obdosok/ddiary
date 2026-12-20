# 0014 — Glycemic Metrics and AGP: Definitions, Data Sufficiency, and Gaps

## Question

How should `:insights` compute TIR, TBR, TAR, GMI and the 24-hour AGP over 7, 14, 30 and 90 days ([spec 6.9](../spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only))? Which range bands and percentiles do the international standards use? When is there enough data to show a metric? How do 1-minute and 15-minute Libre data and gaps count? The answer feeds the EP05 extension of the [`:insights` spec](../specs/0007-insights.md) (T07.1).

## Date

2026-12-20

## Sources

1. Battelino T, et al. Clinical Targets for Continuous Glucose Monitoring Data Interpretation: Recommendations From the International Consensus on Time in Range. Diabetes Care 2019;42(8):1593–1603. doi:10.2337/dci19-0028 (PMC6973648). Tables 1–3 read.
2. Bergenstal RM, et al. Glucose Management Indicator (GMI): A New Term for Estimating A1C From Continuous Glucose Monitoring. Diabetes Care 2018;41(11):2275–2280. doi:10.2337/dc18-1581 (PMC6196826).
3. Danne T, et al. International Consensus on Use of Continuous Glucose Monitoring. Diabetes Care 2017;40(12):1631–1640. doi:10.2337/dc17-1600 (PMC6467165). The later sections were read only as a summary.
4. Bergenstal RM, et al. Recommendations for Standardizing Glucose Reporting and Analysis to Optimize Clinical Decision Making in Diabetes: The Ambulatory Glucose Profile (AGP). J Diabetes Sci Technol 2013;7(2):562–578. doi:10.1177/193229681300700234 (PMC3737658). Partly read as a summary.
5. Riddlesworth TD, et al. Optimal Sampling Duration for Continuous Glucose Monitoring to Determine Long-Term Glycemic Control. Diabetes Technol Ther 2018;20(4):314–316 (PubMed 29565197). Abstract only.
6. Battelino T, et al. Continuous glucose monitoring and metrics for clinical trials: an international consensus statement. Lancet Diabetes Endocrinol 2023;11(1):42–57 (PubMed 36493795). **Not read**: the page was not reachable, so nothing below relies on it.
7. The owner's diapilot backup database (2026-12-15, about 162 days), read only, at the owner's permission ([D387](../journal.md)). Only aggregates appear here; nothing was copied into the repository.

## Findings

### Metric definitions (research)

- **Bands (Source 1, Table 2):** TIR is 70–180 mg/dL (3.9–10.0 mmol/L). TBR level 1 is 54–69 and level 2 is <54. TAR level 1 is 181–250 and level 2 is >250. Each band is reported "as % of readings and time". For adults with type 1 diabetes the consensus goals are TIR >70 %, <70 mg/dL under 4 %, <54 mg/dL under 1 %, >180 mg/dL under 25 % and >250 mg/dL under 5 % (Table 3).
- **Core list (Source 1, Table 2):** days worn, % of time the CGM was active, mean glucose, GMI, CV (goal ≤36 %, Sources 1 and 3), the five bands, and the AGP as the report's chart. Mean glucose and CV are cheap to add next to the bands. Spec 6.9 does not list them yet.
- **GMI (Source 2):** GMI (%) = 3.31 + 0.02392 × mean glucose (mg/dL). GMI (mmol/mol) = 12.71 + 4.70587 × mean glucose (mmol/L). The formula comes from a regression on Dexcom G4 data (N = 528). It needs "at least 10 and preferably 14 or more days" of data. GMI may differ from a laboratory A1C, and in the paper's own pairs 51 % differed by ≥0.3 points. The app must therefore show GMI as a CGM indicator, never as an A1C.
- **AGP (Sources 1, 4):** a 24-hour overlay by local time of day. It shows the median, the 25th–75th band and an outer band. The 2013 standard uses 10th–90th, while the AGP report of the 2019 consensus figure is commonly drawn with 5th–95th. That figure was not readable here, so the 5/95 choice rests on spec 6.9, which already allows both. Neither source fixes a time-of-day bin width or a smoothing method in the parts that were read.
- **Hypoglycaemia events (Source 3, summary):** an event starts after at least 15 minutes below the threshold and ends after 15 minutes at or above 70 mg/dL. Events are not in spec 6.9 and stay out of scope here.

### Data sufficiency (research)

- At least 14 days of wear with the CGM active for 70 % of that time (Sources 1, 3). 14 days of data predict the 3-month mean glucose and TIR well (R² 0.84–0.86). Time below 70 and CV predict less well (0.76 and 0.70), so they need longer windows (Source 5). GMI needs at least 10 days (Source 2). The 2013 AGP standard asks for about 14 days (Source 4).
- Consequence for the periods: 7 days is shorter than the recommended minimum. The 14/30/90-day periods are fine when coverage is at least 70 %.

### Sampling interval and gaps (research + observation)

- The sources compute time shares as a percent of readings and assume a regular sensor interval (1 or 5 minutes). None of them gives a rule for mixed intervals or gaps. ddiary already counts 5-minute slots, taking the newest reading in each slot ([spec 0007 §2](../specs/0007-insights.md), [D142](../journal.md)). With that rule a 1-minute stream and a 5-minute stream weigh the same, and duplicate channels count once.
- **Owner data, 1-minute vs 5-minute (observation, 2026-12-20):** the Libre 2 factory minute stream was put into 1-minute slots and into 5-minute slots. TIR, TBR, TAR, mean and CV changed by at most 0.2 percentage points for 7, 14, 30 and 90 days. The 5-minute slot rule is therefore fine for 1-minute data.
- **Owner data, coverage (observation):** the main 5-minute line has 89 gaps longer than 1 hour (the longest is 54 hours). It also has 15-minute stretches from NFC history, and readings 6–7 minutes apart that leave a slot empty. 44 of 148 rolling 14-day windows fall below 70 % coverage. Over 90 days the own-slot coverage is 70.5 %. If a slot with no reading takes the newest reading at most 10 minutes earlier, coverage is 84.2 % and TIR moves by 0.2 points. Without a short carry-forward, 15-minute history and timing jitter read as missing data and push periods under the 70 % mark wrongly.
- **Which line (observation):** over the last 7 days, the main line the companion shows gives TIR 95 % (mean 121 mg/dL). The factory minute stream gives TIR 64 % (mean 143 mg/dL). The metrics depend on the calibration of the line, not on the analytics rule. That question belongs to [research 0008](0008-libre2-meter-calibration-backtest.md) and the Glucometer Calibration epic. `:insights` uses whatever the standard-visible Level A line is, and it does not choose a channel.

### Recommendation for the `:insights` spec (EP05)

1. **Bands:** TIR counts against the user's `TargetRange`, inclusive, as the 24-hour tile does. TBR is below the range low, with a level-2 share below 54 mg/dL. TAR is above the range high, with a level-2 share above 250 mg/dL. The 54 and 250 thresholds are fixed consensus values, not settings. With the default range of 70–180 the numbers equal the consensus bands. `LO` counts in <54 and `HI` in >250.
2. **Slots:** one 5-minute slot grid for every period (288 slots a day). A slot takes its own newest reading, otherwise the newest reading up to 10 minutes earlier, never across a longer gap. The same rule is applied to the 24-hour tile, so the tile and the periods agree.
3. **Coverage and sufficiency:** report the covered share and the number of days with any data. Mark a period "not enough data" below 70 % coverage. Mark 7 days as shorter than the 14 days recommended. GMI needs at least 10 days with data, and the app never calls it A1C.
4. **Also report:** mean glucose and CV.
5. **AGP:** use local time of day from each reading's stored UTC offset. Use the 5th/25th/50th/75th/95th percentiles in 15-minute time-of-day bins pooled over the period, with no clinical smoothing claim. Leave a bin empty when it has fewer than 5 days of values. The bin width and the minimum count are design choices for the prototype, not research.
6. **Not shown:** consensus goals (for example ">70 %") next to the numbers. Showing goals reads closer to advice, so it was an open question for the owner. Owner 2026-12-20 (D367): show them small and grey as consensus references, and use 5–95 for the AGP outer band. Events, LBGI/HBGI and time in tight range 70–140 are also left out.

## Confidence and caveats

- The bands, the GMI formula and the 14-day / 70 % rule come from verified text of Sources 1–3. The AGP percentile choice (5/95 vs 10/90) and bin width are not settled by the parts read, and Source 6 was not read. Read the 2023 consensus before the spec is approved.
- GMI was derived on Dexcom G4 data. Its fit for Libre data is not established by Source 2.
- The owner data covers one person and one backup. The channel gap (95 % vs 64 % TIR) is a calibration finding to pass on, not an analytics result.
- The 10-minute carry-forward is a ddiary rule, measured on owner data, not a published standard (hypothesis until the spec adopts it).

## Used by

- [`:insights` module spec](../specs/0007-insights.md) EP05 section (T07.1), UI spec 0008 (T10.14).
