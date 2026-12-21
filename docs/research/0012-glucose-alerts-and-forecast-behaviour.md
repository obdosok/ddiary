# 0012 — Glucose Alert Behaviour, Forecast Inertia and Predictive Low

## Question

**Part A (alerts, 2026-12-20):** how often should ddiary's Level B low, high and "no glucose data" notifications repeat, when do they re-arm, should they override Do Not Disturb, and how is alarm fatigue kept low ([spec 10.3](../spec.md#10-open-questions-for-the-next-iteration))?

**Part B (forecast, literature 2026-12-20; calibration pending):** forecast curve inertia, the confidence band and the 20–30 minute predictive low alert ([spec 10.7](../spec.md#10-open-questions-for-the-next-iteration), [6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [6.7](../spec.md#67-live-analysis-and-hypoglycemia-risk-notifications-level-f-full-only)). The literature part is below; the numbers that need ddiary's own model (band width, slope cap, alert trade-off) are calibrated by backtest after the model epic's research 0009 and 0010.

## Date

2026-12-20 (Part A; Part B literature)

## Sources

All accessed 2026-12-20. Primary clinical, regulatory, manufacturer and platform sources only; no other app's code was read.

1. Battelino T et al. International Consensus on Time in Range. Diabetes Care 2019;42:1593. https://pmc.ncbi.nlm.nih.gov/articles/PMC6973648
2. Danne T et al. International Consensus on Use of Continuous Glucose Monitoring. Diabetes Care 2017;40:1631. https://diabetesjournals.org/care/article/40/12/1631/37000
3. Koutroukas V et al. Hypo-METRICS: definitions of level 1/2 sensor hypoglycaemia. Diabetes Obes Metab 2026;28:775. https://pmc.ncbi.nlm.nih.gov/articles/PMC12673437/
4. Tauschmann M, Forlenza G et al. ISPAD Clinical Practice Consensus Guidelines 2022: Diabetes technologies: glucose monitoring. Pediatr Diabetes 2022;23:1390. https://ispad.org/asset/92427D7E%2D1C3D%2D4717%2D8BD23C35B3B17FAF
5. Shivers JP et al. "Turn it off!": diabetes device alarm fatigue considerations. J Diabetes Sci Technol 2013;7:789. https://pmc.ncbi.nlm.nih.gov/articles/PMC3869147
6. Dexcom G7 User Guide AW00078-10 Rev 004 (01/2025). https://www.usmed.com/wp-content/uploads/2025/12/G7-CGM-Users-Guide-compressed.pdf
7. Dexcom FAQ: app sounding every 5 minutes. https://www.dexcom.com/en-us/faqs/how-do-i-stop-my-dexcom-g7-app-from-sounding-every-5-minutes
8. Puhr S et al. Real-World Hypoglycemia Avoidance with a CGM's Predictive Low Glucose Alert. Diabetes Technol Ther 2019;21:155. https://pubmed.ncbi.nlm.nih.gov/30896290/
9. 21 CFR 862.1355, integrated continuous glucose monitoring system (iCGM special controls). https://www.law.cornell.edu/cfr/text/21/862.1355
10. Abbott: common FreeStyle Libre alarm questions. https://www.freestyle.abbott/us-en/libre-living/common-libre-alarm-questions.html
11. Abbott UK: FreeStyle Libre 2 optional glucose alarms. https://www.freestyle.abbott/uk-en/support/freestyle-libre2-alarms.html
12. Abbott FAQ: repeat behaviour of glucose alarms in the Libre app. https://www.freestyle.abbott/en-us/support/faq/alarms/repeat-behavior-of-glucose-alarms-in-the-libre-app.html
13. UCLH: urgent field safety notice, FreeStyle LibreLink and Libre 3 Android apps (2023). https://uclh.nhs.uk/our-services/find-service/children-and-young-peoples-services/children-and-young-peoples-diabetes/diabetes-blog-news-and-updates/urgent-field-safety-notice-freestyle-librelink-and-freestyle-libre-3-android-apps
14. Medtronic MiniMed 780G System User Guide with Guardian 4 Sensor, Appendix B. https://www.minimed.com/content/dam/documents/en-us/MiniMed-780G-system-user-guide-with-Guardian-4-sensor%20(2).pdf.coredownload.inline.pdf
15. Android reference: NotificationManager and NotificationChannel. https://developer.android.com/reference/android/app/NotificationManager , https://developer.android.com/reference/android/app/NotificationChannel
16. Android guide: create a notification. https://developer.android.com/develop/ui/views/notifications/build-notification
17. Android 14 behaviour changes (full-screen intent). https://developer.android.com/about/versions/14/behavior-changes-14
18. Sparacino G et al. Glucose concentration can be predicted ahead in time from CGM sensor time-series. IEEE TBME 2007;54:931. doi:10.1109/TBME.2006.889774
19. Palerm CC, Bequette BW. Hypoglycemia detection and prediction using CGM: a study on hypoglycemic clamp data. J Diabetes Sci Technol 2007;1:624. https://pmc.ncbi.nlm.nih.gov/articles/PMC2769657
20. Facchinetti A, Sparacino G, Cobelli C. An online self-tunable method to denoise CGM sensor data. IEEE TBME 2010 (bibliographic details not verified). https://www.research.unipd.it/handle/11577/2468222
21. LoopDocs: Algorithm, Prediction (project documentation, not code). https://loopkit.github.io/loopdocs/operation/algorithm/prediction
22. Zecchin C et al. How much is short-term glucose prediction in T1D improved by adding insulin delivery and food intake information? J Diabetes Sci Technol 2016;10:1149. doi:10.1177/1932296816654161
23. Prendin F et al. Forecasting of glucose levels and hypoglycemic events: linear vs nonlinear data-driven algorithms on CGM data only. Sensors 2021;21:1647. https://pmc.ncbi.nlm.nih.gov/articles/PMC7956406
24. De Bois M, Ammi M, El Yacoubi MA. GLYFE: review and benchmark of personalized glucose predictive models in T1D. arXiv:2006.15946 (2020). https://arxiv.org/abs/2006.15946
25. Sivananthan S et al. Assessment of blood glucose predictors: the prediction-error grid analysis. Diabetes Technol Ther 2011 (details not verified). https://pubmed.ncbi.nlm.nih.gov/21612393/
26. Del Favero S, Facchinetti A, Cobelli C. A glucose-specific metric to assess predictors and identify models. IEEE TBME 2012;59:1281. doi:10.1109/TBME.2012.2185234
27. Dassau E et al. Real-time hypoglycemia prediction suite using continuous glucose monitoring. Diabetes Care 2010;33:1249. https://pmc.ncbi.nlm.nih.gov/articles/PMC2875433
28. Spiegelhalter D, Pearson M, Short I. Visualizing uncertainty about the future. Science 2011;333:1393. doi:10.1126/science.1191181
29. Ruginski IT et al. Non-expert interpretations of hurricane forecast uncertainty visualizations. Spatial Cognition and Computation 2016;16:154. doi:10.1080/13875868.2015.1137577
30. Abraham SB et al. Improved real-world glycemic control with CGM system predictive alerts. J Diabetes Sci Technol 2021;15:91. https://pmc.ncbi.nlm.nih.gov/articles/PMC7783013
31. Medtronic MiniMed 780G pediatric protocol NCT05574062 (Suspend before low criteria). https://cdn.clinicaltrials.gov/large-docs/62/NCT05574062/Prot_000.pdf
32. Forlenza GP et al. Predictive low-glucose suspend reduces hypoglycemia: PROLOG trial. Diabetes Care 2018;41:2155 (PMCID not verified). https://pmc.ncbi.nlm.nih.gov/articles/PMC6150433
33. Tashman LJ. Out-of-sample tests of forecasting accuracy: an analysis and review. Int J Forecast 2000;16:437. doi:10.1016/S0169-2070(00)00065-0

## Findings

### Part A: alert behaviour

**Clinical basis `research`.**
- Level 1 hypoglycaemia is 54–69 mg/dL (3.0–3.8 mmol/L), level 2 below 54 mg/dL (3.0 mmol/L) [1].
- A CGM hypoglycaemia episode starts after at least 15 minutes below the threshold and ends after at least 15 minutes at or above 70 mg/dL [2][3]. This end rule is the only published recovery criterion found; it is the basis for re-arming.
- ISPAD 2022 advises personalised alerts, starting wide (about 70–250 mg/dL) and adding predictive alerts later; it names too many alarms as a reason people stop using CGM [4].
- Alarm fatigue: frequent unnecessary alarms reduce the response to true ones; time-critical alarms should be distinct and persist until addressed [5].
- Lower thresholds alarm falsely more often: Dexcom G7 labelling reports about 49 % false alerts at a 55 mg/dL low alert against 13 % at 70 mg/dL [6]. A predictive low alert on by default was followed by less time below range in an observational, manufacturer-authored study [8].
- The iCGM special controls require alert performance in labelling but prescribe no repeat or snooze values [9]; ddiary is not a medical device and cites them only as a benchmark.

**Manufacturer behaviour `research`.**

| System | Alert | Default | Repeat | Silencing | Do Not Disturb |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Dexcom G7 [6][7] | Urgent low | 55 mg/dL, fixed | every 5 min until acknowledged | cannot be turned off; "Silence All" up to 6 h | sounds on a muted phone; Android app needs DND access |
| Dexcom G7 | Urgent low soon | 55 mg/dL within 20 min, on | per-alert snooze off | can be turned off | as low |
| Dexcom G7 | Low / high | 70 / 250 mg/dL | snooze off by default; high has a "delay first alert" | yes | per alert |
| Dexcom G7 | Signal loss | about 20 min | every 5 min until acknowledged | can be turned off | technical alert |
| Libre 2 Plus / 3 Plus [10][11][12] | Low / high | 70 / 250 mg/dL | every 5 min until dismissed, then once per episode | yes | "Override DND" per alarm, needs DND access on Android |
| Libre 2 | Predictive low | 10, 20 or 30 min ahead | not stated | yes | override per alarm |
| Libre | Signal loss | 20 min | not stated | yes | Abbott advises keeping it on with DND override after lost Android alarms [13] |
| MiniMed 780G [14] | Low / high | 60 / 250 mg/dL | low snooze 20 min, high snooze 1 h | fixed low alarm at 64 mg/dL cannot be silenced | an uncleared alert becomes a siren at 10 min |
| MiniMed 780G | Lost sensor signal | 30 min | not stated | escalates | siren at 10 min |

**Android platform `research`.**
- A channel's importance, sound and vibration are fixed when it is created; the user owns them afterwards, so a changed default needs a new channel id [15][16].
- `setBypassDnd(true)` works only with notification-policy access and only before the user edits the channel [15]; the access is granted by the user in system settings.
- Under "alarms only" Do Not Disturb, only `CATEGORY_ALARM` notifications pass; nothing passes "total silence" [15].
- From Android 14 the full-screen intent permission is granted by default only to calling and alarm-clock apps [17]; without it an alert falls back to a heads-up notification.
- `setOnlyAlertOnce()` keeps updates silent, so a repeat must be a deliberate re-post [16].

**Conclusion for ddiary (lead decision, [D323](../journal.md)).** The defaults below follow the sources where they agree; values no source fixes are marked `hypothesis` and are settings, never model parameters.
- **Repeat until acknowledged:** every alert re-posts every 5 minutes until the user acknowledges it (dismiss or the "OK" action), as Dexcom and Libre do [7][12].
- **Low (the user's lower bound):** fires on the first standard-visible reading below the bound; after acknowledgement once per episode, with a re-alert if still below after 20 minutes (settable 5–60 minutes or off; Medtronic's low snooze [14]; the default `hypothesis`).
- **High (the user's upper bound):** once per episode after acknowledgement; re-alert off by default (settable 1–3 hours); optional "delay first alert" 0–60 minutes, default 0 [6].
- **Re-arm:** an episode ends, and the alert re-arms, after at least 15 minutes of standard-visible readings on the in-range side of the bound [2][3]. A value margin against flapping is not added until the owner's Libre 2 one-minute data is checked (`hypothesis`).
- **No glucose data:** after N minutes (default 20, 15–60 or off, [spec 5.1](../spec.md#51-global-units-target-range-and-language-mixed-levels-a-b)) as Dexcom and Libre [6][10]; repeats every 5 minutes until acknowledged, then every 30 minutes while the gap lasts (`hypothesis`); cleared when data returns.
- **Do Not Disturb:** override is per alert and needs the user's notification-policy access, asked with an explanation and never required; when granted, default on for low and no data, off for high (`hypothesis`). Alert channels use `CATEGORY_ALARM` for low and no data. No full-screen intent in the first version.
- **Channels:** separate channels for low, high and no data (later predictive low), apart from the silent ongoing channel ([ADR 0009](../adr/0009-background-service-and-tick.md)); new defaults go to new channel ids.
- **Owner decisions** ([D328](../journal.md)): no fixed alert that cannot be turned off, every alert can be switched off; a global silence of up to 6 hours covers all alerts, low and no data included; no escalation to a louder channel, instead a setting plays the alerts with vibration only, without sound; the lock screen shows a neutral title only, details after unlock; the default bounds are 70–180 mg/dL until the user sets a target range.
- **Owner decision, as in diapilot** ([D330](../journal.md), supersedes D328 where they differ): no global silence; the low alert pauses for 5–45 minutes (default 20) after a carb is logged during the low, never past a 25-minute persistence window; a low lasting 25 minutes (settable 10–60) escalates to an alarm that repeats every 10 minutes whatever was acknowledged or paused; the no-data alert cannot be turned off or paused and repeats at most every 45 minutes; the full alert shows on the lock screen; vibration only stays; the night gentle mode belongs to the predictive alert (Part B).
- **Comparison with diapilot**, the owner's earlier private app, from its source; its settings are SharedPreferences and are not in the database backup ([D329](../journal.md)). Same as D328: the low alert can be switched off, confirmed lows included, so nothing is forced on; a sound setting where off means vibration only, the tone on the alarm stream. Different: no global silence, only a pause of 5–45 min (default 20) after a logged rescue carbohydrate, which never outlasts a 25-minute persistence window; the no-data alert has no switch and no silence, with a 45-minute cooldown; at night (0–7 h) a gentle buzz escalates to the full alarm if not acknowledged, and a low lasting 25 min escalates; the lock screen shows the full alert.

### Part B: forecast inertia, band and predictive low

Literature only; the ddiary values marked "backtest" are set after research 0009 and 0010 on the owner's own history, never from this table alone.

- **Inertia** (`research`): trend extrapolation fitted on recent readings anticipates threshold crossings by about 20 minutes at a 30-minute horizon [18]; a Kalman estimate of level and rate predicts better with the acceleration term left out [19] and lags less than a moving average [20]. Loop's documented blend gives the momentum (linear fit over the last 15 minutes) full weight at 5 minutes fading to zero by 20 minutes, ramps the insulin and carb effects to full weight by 20 minutes, and fades a retrospective correction to zero by 60 minutes [21]. Adding carb and insulin data helps mostly after meals (about 10–15% lower error at 30–60 minutes) [22]. No source caps how fast the predicted slope may change.
- **Accuracy by horizon** (`research`): good CGM-based models reach roughly 20 / 32 / 46 mg/dL RMSE at 30 / 60 / 120 minutes against 28 / 41 / 58 for repeating the current value [23], [24]; the real time gain at 30 minutes is only 5–10 minutes [23], [24]. Nothing reports accuracy beyond 120 minutes. Prediction-specific metrics are PRED-EGA [25] and gRMSE [26], always beside the repeat-current-value baseline.
- **Band** (`research`): Kalman or statistical predictors give error bounds [27]; empirical error quantiles per horizon from a backtest are the direct alternative. Lay readers misread a widening cone as the danger growing [28], [29]. No T1D study checks band coverage by horizon or how patients read a glucose band.
- **Predictive low** (`research`): Dexcom Urgent Low Soon fires at a predicted 55 mg/dL within 20 minutes, about 0.6–0.9 times a day, and mutes other low alerts for 30 minutes [8]; Medtronic acts only when glucose is within 70 mg/dL of the limit and predicted to reach limit + 20 mg/dL within 30 minutes [31]; Tandem Basal-IQ suspends on a predicted 80 mg/dL within 30 minutes and cut readings below 70 mg/dL by 31% in an RCT [32]. Guardian Connect's predictive alerts were not followed by an excursion in about 59% of cases [30]. Research algorithms reach about 80–90% recall at about 60–65% precision and 0.76 false alarms a day [19], [23]; requiring the prediction to cross twice within 10 minutes adds persistence [27]. No manufacturer publishes sensitivity or false-alert rates, and no peer-reviewed rule suppresses the alert after carbs.
- **Backtest protocol** (`research`): split by time and test on the most recent days [23], [24], [33]; an event is CGM below 70 mg/dL after six readings above, a hit is an alert 5–45 minutes before it, and an alert with no event within 40 minutes is false [23].
- **ddiary proposal** (`hypothesis`, for the `:forecast` module spec 0012): a Kalman-smoothed start, Loop-style momentum fading by 20 minutes into the model forecast, no acceleration term; a slope-change cap set by backtest; a band from the owner's own per-horizon error percentiles (backtest), drawn as a fading fan with a caption that it shows uncertainty, not risk, and the tail past 120 minutes shown as low confidence; a predictive low when the forecast reaches the low bound within 20 minutes, current glucose is within 70 mg/dL of it, on two consecutive evaluations, then 30 minutes muted; observational wording only ("forecast reaches X in about N minutes"), no treatment text; released only if a backtest on the owner's history reaches at least 80% recall and at most one false alert a day.
- The predictive low alert is shown instead of, never together with, the low alert within one fall, as Dexcom does [6], [8], and starts opt-in per ISPAD [4].

## Confidence and caveats

- Part A rests on consensus statements, guidelines and manufacturer documents, not on trials comparing repeat intervals; no study compares snooze lengths directly.
- Dexcom's urgent-low repeat after acknowledgement, the full Libre 3 manual, the full ADA 2026 section 7 text and the 2023 consensus wording on episode ends were not read.
- Android: Doze and exact-alarm behaviour of the no-data timer rely on the existing tick ([ADR 0009](../adr/0009-background-service-and-tick.md)); Android 15 DND "Modes" and vendor battery killers were not researched.
- The alert defaults are product settings for self-monitoring, not clinical advice.
- Part B: bibliographic details of [20], [25] and [32] were not opened in full text; Loop is cited from its documentation, not code; the trial and manufacturer results in [8], [30], [31] and [32] concern pumps or CGM apps, not a visual-only forecast.

## Used by

- [spec 10.3](../spec.md#10-open-questions-for-the-next-iteration) (settled by Part A)
- [spec 6.6](../spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [6.7](../spec.md#67-live-analysis-and-hypoglycemia-risk-notifications-level-f-full-only) and the `:forecast` module spec 0012 (Part B, to be written)
- [T07.3](../tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md), [T11.50](../tasks/C11/T11.50-app-full-glucose-alert-notifications.md)
