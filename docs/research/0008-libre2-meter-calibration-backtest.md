# 0008 — Libre 2 Meter Calibration Methods: Backtest on the Owner's Data

## Question

An EU FreeStyle Libre 2 is read through the OOP2 helper, which returns Abbott's factory-algorithm glucose once a minute. Should fingerstick (meter) checks correct that value, and if so, how? The constraints are a fresh start with no calibration on every new sensor, nothing carried over from the previous sensor, and an optional rewrite of recent history. This note compares candidate methods on the owner's own data, explains why the companion app's current method (MeterCal) disagreed with the meter, and describes how xDrip+ calibrates.

## Date

2026-12-19

## Sources

1. The owner's private companion app source (read-only, at the owner's request): its two-layer meter calibration, its minute-to-main fit, and how it writes the main line in own-BLE mode, plus its journal of the calibration history. Nothing from it is copied here.
2. The owner's private companion database, read at the owner's request. It was the newest snapshot, covering about 128 days and 9 sensors. Tables used: meter checks, the OOP2 minute stream (BLE, with NFC-decoded minutes as a fallback), the main 5-minute line, the presented (displayed) values and the sensor registry. No values are copied into the repository.
3. xDrip+ source, local clone at commit `dc9cc36` (2026-07-08), accessed 2026-12-19: `models/Calibration.java` (classic weighted least squares, slope parameter sets including the Libre2-app set, the weighting, the out-of-bounds slope handler and the history rewrite), `calibrations/XDripOriginal.java`, `calibrations/LastSevenUnweightedA.java`, `calibrations/Datricsae.java`, `LibreReceiver.java`, `LibreAlarmReceiver.java`, `AddCalibration.java` (the interstitial-lag offset), `res/xml/pref_advanced_settings.xml` and `res/values/arrays.xml` (the "OOP2 algorithm calibration" preference).
4. ISO 15197:2013 accuracy limits for blood glucose meters: at least 95 % of results within ±15 mg/dL below 100 mg/dL and within ±15 % at or above 100 mg/dL.

## Findings

### How xDrip+ calibrates (described, not copied)

- **Classic algorithm.** xDrip+ fits a weighted least-squares line from the sensor value to the meter value. It uses the current sensor's calibrations from the last 4 days. Each point's weight combines three things:
  - a trend confidence that falls linearly to zero at 4 mg/dL/min;
  - a glucose-level confidence, a quadratic in meter BG that is highest around 185 mg/dL;
  - a recency factor across the span of the sensor's calibrations.

  The newest calibration is added once more with extra weight (proportional to the number of calibrations). A single calibration gives slope 1 with an offset. In the default Dexcom set, an out-of-band slope is replaced with a fallback: below 0.70–0.75 the fallback depends on sensor age, and above 1.5–1.6 it is fixed at 1.4–1.5. The intercept is then recomputed through the last calibration.
- **Libre2-app parameter set.** This set applies when xDrip+ receives Libre 2 values from the patched app or OOP2 ("LibreReceiver"). It fixes all slope bounds at 1 and clamps the intercept to −40…+20 mg/dL. In practice that is an offset taken from the latest check, asymmetrically limited, that never decays. Calibration is opt-in through the preference "OOP2 algorithm calibration", which offers no calibration, calibrate raw (the default) or calibrate glucose (experimental).
- **Pairing and history rewrite.** For a back-dated check, xDrip+ pairs the fingerstick with the sensor reading about 10 minutes later (its interstitial-lag estimate). The rewrite is limited to the last 2 readings, or about 30 if the user enables history rewriting. Once there are 3 or more calibrations, the rewrite blends linearly from the new line toward the old values.
- **Plugins.** LastSevenUnweightedA (plain regression over the last 7 checks, with no sanity bounds) and Datricsae (slope 0.5–1.7, outlier trimming from 4 checks) are experimental. XDripOriginal only reads back the classic result.

### Data (aggregate)

- 43 meter checks; 39 have a factory minute value within ±5 min. That is 2–6 checks per sensor (median 5) across 9 sensors (observation).
- Meter range: 40–318 mg/dL. 12 checks are below 90, 3 below 70 and 18 above 180 (observation).
- Sensor age at the check: 12 checks on day 1, 8 on days 2–3, 13 on day 4 or later, and 6 unknown (observation).
- Glucose rate at the check, from the ±15 min minute stream: |rate| ≤ 0.5 mg/dL/min for 25 checks and > 1.1 mg/dL/min for 5 (observation).
- No LibreLink values exist in the database, so agreement with LibreLink cannot be measured. The OOP2 value is produced by Abbott's own algorithm, so it is expected to match LibreLink closely (hypothesis).

### Backtest: forward in time, zero calibration at every new sensor

Each check is predicted only from earlier checks of the same sensor. The value scored is the calibrated stream at the check time, which is what the user would have seen. The first check of every sensor is therefore always scored as factory. Errors are prediction minus meter, in mg/dL. "Low" means a meter value below 90 (n = 12). "Over-read" counts low checks that the method read more than 15 mg/dL too high (hypo masking). The last column is the paired bootstrap 95 % CI of the change in MAE against factory (all observation).

| Method | n | MAE | MedAE | MARD % | Bias | Low MAE | Low bias | Over-read lows | ±15/15 % | ΔMAE vs factory [95 % CI] |
|---|---|---|---|---|---|---|---|---|---|---|
| a. Factory (no calibration) | 39 | 13.8 | 13.0 | 11.0 | −6.8 | 12.1 | −8.2 | 0 | 85 | — |
| b. MeterCal on factory input, no inheritance | 39 | 18.0 | 16.3 | 16.7 | −1.9 | 20.1 | +3.0 | 3 | 72 | +4.2 [+0.8, +8.2] |
| c1. xDrip+ classic WLS (Dexcom bounds) | 39 | 16.1 | 12.0 | 13.4 | −1.1 | 17.1 | −6.8 | 1 | 69 | +2.3 [−1.2, +6.2] |
| c2. xDrip+ Libre2-app (slope 1, last offset, −40/+20) | 39 | 15.7 | 10.0 | 12.8 | −4.2 | 14.8 | −13.0 | 0 | 74 | +1.9 [−0.9, +4.8] |
| d. Last offset, no decay | 39 | 16.6 | 16.0 | 14.0 | −2.9 | 17.8 | −11.4 | 2 | 67 | +2.8 [−0.2, +5.9] |
| d. Last offset, half-life 24 h | 39 | 14.5 | 10.0 | 12.1 | −4.7 | 14.1 | −10.6 | 0 | 82 | +0.7 [−1.1, +2.7] |
| d. Last offset, half-life 12 h | 39 | 13.8 | 9.9 | 11.4 | −5.3 | 12.7 | −10.2 | 0 | 82 | +0.0 [−1.7, +1.8] |
| d. Last offset, half-life 6 h | 39 | 13.8 | 9.8 | 11.1 | −5.9 | 12.1 | −9.8 | 0 | 85 | −0.0 [−1.2, +1.2] |
| d. Last ratio (multiplicative), no decay | 39 | 22.5 | 19.0 | 15.8 | +6.3 | 16.3 | −2.3 | 2 | 67 | +8.7 [+2.9, +16.4] |
| e. Offset-then-slope (≥2 checks, slope at ≥3 checks and ≥72 mg/dL spread, band 0.8–1.25, lag-10 pairing, guard 1.1) | 39 | 14.4 | 12.0 | 11.4 | −4.7 | 12.0 | −5.8 | 1 | 80 | +0.6 [−1.3, +2.6] |
| f. Time-weighted mean offset, half-life 12 h, guard 1.1 | 39 | 13.4 | 10.0 | 10.5 | −4.1 | 10.8 | −7.6 | 0 | 82 | −0.4 [−2.0, +1.3] |
| f. Last offset, half-life 12 h, guard 0.5 | 39 | 13.7 | 11.0 | 11.1 | −5.5 | 12.3 | −10.0 | 0 | 85 | −0.1 [−1.3, +1.0] |
| **f. Last offset, half-life 12 h, guard 1.1** | 39 | **13.2** | 9.9 | **10.5** | −4.7 | 11.2 | −8.7 | 0 | 85 | −0.6 [−2.0, +0.8] |
| f. Last offset, half-life 12 h, guard 2.0 | 39 | 13.8 | 9.9 | 11.4 | −5.3 | 12.7 | −10.2 | 0 | 82 | +0.0 [−1.7, +1.8] |
| f. Same as the bold row, offset clamped −30/+15 | 39 | 13.4 | 8.0 | 10.7 | −5.5 | 11.6 | −9.4 | 0 | 85 | −0.4 [−1.7, +0.8] |
| *Deployed: what the companion app displayed* | 29 | 39.2 | 29.3 | 31.5 | −15.4 | 34.6 | **+34.5** | 6 of 8 | 38 | (factory on the same 29: MAE 13.9) |

- On the subset of checks that have at least one earlier check in the sensor (n = 30), the ranking is the same: factory MAE 14.1, MeterCal 19.6, xDrip+ classic 17.1, last offset with 12 h half-life and guard 1.1 13.4 (observation).
- Varying the half-life between 6 and 18 h moves MAE only within 13.2–13.6, and lag-10 pairing does not improve the offset methods (13.5 against 13.2). No calibration method beats factory by more than its noise; every CI includes zero or lies above it (observation).
- **Slope.** The pooled Theil–Sen slope of meter against factory is 0.95 (observation). Per-band median residuals (meter minus factory) are +6, +14 and −0.5 mg/dL below 90, at 90–180 and above 180, so there is no consistent slope to learn (observation).
- **Sensor age.** Factory MAE is 15.1 on day 1 (bias −10.4), 10.1 on days 2–3 and 14.5 from day 4 (observation). On day 1, no method can do better, because the first check is always uncalibrated.
- **Residual persistence.** The meter-minus-factory residual is about as noisy within a sensor as across all sensors: SD 15.8 in both cases. Consecutive checks of the same sensor are barely correlated: r = −0.43 (n = 6) under 6 h apart, 0.31 (n = 11) at 6–24 h and 0.15 (n = 13) beyond 24 h (observation). A check therefore carries little information about the next one, beyond a short-lived offset.
- **Lag.** The residual grows with the glucose rate: about +14 mg/dL per 1 mg/dL/min, r = 0.56 (observation). Pairing the meter value with the factory value 10 min later lowers factory MAE from 12.9 to 10.1 (n = 34) (observation). This matches the 5–15 min blood-to-interstitial lag reported in the literature (research). Adding a causal trend term (factory + 5–10 min × backward 15-min rate) lowers factory MAE to 12.7–12.8, without calibration (observation). This is a display or prediction question, not a calibration one.
- **Meter noise.** The meter itself is allowed ±15 mg/dL / ±15 % (research, ISO 15197). A factory MAE of about 14 mg/dL is the same order as meter error plus lag, so little remains for calibration to remove (hypothesis).

### Retroactive rewrite

Setup: when a check arrives, the window up to N hours back is rewritten with the calibration fitted on that check (excluding the earlier check being scored). It is applied either at full strength ("no decay") or faded with a backward half-life. The held-out earlier check in that window is scored. This is an observation, but the data are very thin.

| Window N | Held-out checks | Factory | Last offset 12 h: online | Rewrite, no decay | Rewrite, 6 h back half-life | Rewrite, 3 h back half-life |
|---|---|---|---|---|---|---|
| 2 h | 1 | 23.0 | 14.3 | 10.0 | 10.0 | 10.1 |
| 6 h | 6 | 15.3 | 12.4 | 23.8 | 18.5 | 15.4 |
| 12 h | 8 | 15.1 | 13.9 | 24.4 | 19.3 | 16.5 |
| 24 h | 17 | 14.8 | 13.5 | 17.7 | 15.4 | 14.6 |

- Rewriting 6–24 h makes the held-out checks worse for every method tried. That includes MeterCal and xDrip+ classic, except where their own online error was already larger. The shorter the backward fade, the smaller the harm (observation).
- Only one check pair falls within 2 h, so a short rewrite cannot be judged from these data.
- This fits the low persistence of residuals: an offset seen now usually was not there a few hours ago (hypothesis).

### Why the companion app diverged from the meter

1. **The main line it calibrated was itself collapsing.** In own-BLE mode, the main 5-minute line is written as the minute-to-main fit applied to the factory minute value. The fit is then re-estimated repeatedly over a rolling 24 h window against that same main line. Over the months, the main line's slope against factory fell steadily from ≈1.0 (early July) to ≈0.5 (October–November), and its intercept rose to ≈+50 mg/dL. The result was a compressed scale: by October it read ≈35 mg/dL low at 150, ≈60 low at 200 and ≈+15–45 mg/dL high below 50 (observation).

   The likely mechanism is regression dilution in a self-referencing least-squares refit: pairing jitter shrinks the slope on every refit (hypothesis, consistent with the trend). The raw main line had MAE 41.7 against the meter, while the factory value it was derived from had MAE 13.8 (observation).
2. **The meter lens could not undo the compression and turned it into hypo masking.** Undoing a ×0.5 compression needs a slope of about 2, but MeterCal's slope band ends at 1.5. MeterCal therefore fell back to median offsets. Most checks were taken high (18 of 39 above 180), so the offsets were large and positive, and adding them at low glucose read high.

   What the app actually displayed had MAE 39.2 and a low-range bias of +34.5 mg/dL. 6 of 8 low checks were over-read by more than 15 mg/dL, against 0 of the same 8 for factory (observation). Previous-sensor inheritance spread one sensor's offset to the next.
3. **Even on clean factory input, persistent layers fit noise.** Run directly on the factory value, without inheritance, MeterCal is still worse than factory: MAE +4.2 [+0.8, +8.2], and 3 low checks over-read (observation). Its non-decaying median offset from 2 checks and its Theil–Sen slope from 3 checks lock in errors that do not persist between checks (see residual persistence). Its rate guard of about 1.08 mg/dL/min, which was also judged on a sparse stream before a later fix, lets lag-affected pairs in. The same weakness affects the non-decaying xDrip+ variants (c1, c2, d without decay) (observation).

## Recommendation

- **Default: factory, no calibration.** Show the OOP2 value as-is. A new sensor starts with nothing and inherits nothing.
- **Optional user-enabled "meter offset" lens.** It never adds a slope and never persists.
  - **Pair:** the meter value with the nearest factory minute within ±5 min of the check time.
  - **Rate guard:** accept the pair only when |rate| ≤ 1.1 mg/dL/min. Compute the rate as a linear fit of the minute stream over ±15 min, so the pair is decided 15 min after the check. With no rate available, the check is shown as a check but does not calibrate.
  - **Sanity:** ignore pairs with |meter − factory| > 90 mg/dL as likely entry or strip errors.
  - **Correction:** offset = meter − factory from the latest accepted check, clamped to −30…+15 mg/dL. The asymmetric clamp limits upward corrections, because those mask lows (design choice; xDrip+ uses −40/+20).
  - **Decay and lifetime:** the offset decays with a 12 h half-life (6–18 h perform the same), applies from the check forward, and a new accepted check replaces it.
  - **Minimum checks:** 1. There is no multi-check line and no slope term; the pooled slope is 0.95 with no evidence of more.
  - **Sensor boundary:** the lens is cleared at sensor change (sensor serial or start).
- **Lag:** do not lag-shift the pairing for the offset; it showed no gain. Treat the ≈10 min interstitial lag as a display or forecast concern, not calibration.
- **Retro rewrite:** off by default. If enabled, limit it to at most 2 h before the check, fading with a backward half-life of 1–3 h. The data show harm at 6–24 h and cannot validate 2 h (n = 1).
- **Safety:** never lower the displayed value's alarm sensitivity through calibration. Because of the clamp, the lens can raise a low reading by at most 15 mg/dL.

## Confidence and caveats

- **Low confidence in any gain from calibration.** The best method changes MAE by −0.6 mg/dL with a CI of [−2.0, +0.8], which is indistinguishable from factory. High confidence that persistent offset or slope methods, and the deployed pipeline, are worse.
- One person, 9 sensors, 39 paired checks (12 below 90, only 3 below 70). Low-range numbers rest on very few checks.
- The meter is the reference but has its own ±15 mg/dL / ±15 % error, and its brand and strip lot are unknown.
- The first sensor's start date is unknown, and one sensor boundary comes from a journal note. Sensor age is missing for 6 checks.
- Retro-rewrite results rest on 1–17 held-out checks.
- xDrip+ behaviour is described from source at one commit; plugins and parameters may differ in other versions.
- No LibreLink comparison was possible.

## Used by

- [Later: Glucometer Calibration](../epics.md#later-glucometer-calibration) planning ([D206](../journal.md)–[D208](../journal.md)), [`:calibration` module spec](../specs/0010-calibration.md), [T08.3](../tasks/C08/T08.3-calibration-meter-offset-engine.md).
