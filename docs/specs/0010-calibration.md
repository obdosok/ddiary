# Module Spec: `:calibration` — Direct CGM Pipeline and Meter Offset Lens

Level F KMP module, `full` only (`com.ddiary.calibration`). See [spec 2.4](../spec.md#24-calibrating-a-new-sensor-with-a-glucometer-level-f-full-only), [ADR 0011](../adr/0011-direct-libre2-reading-with-oop2.md) Sections 2–3, [spec 0009](0009-data-f.md), and [research 0008](../research/0008-libre2-meter-calibration-backtest.md).

## Why

- The factory value of a Libre 2 is often close to the meter, but at times it reads clearly high or low against it (owner, [D210](../journal.md)); a fingerstick should be able to correct the shown value for a while, without the persistent fits that made the companion's values read high at lows ([research 0008](../research/0008-libre2-meter-calibration-backtest.md)).

## Public Types & Entrypoints

- `DirectCgmPipeline` (T08.7): its own input values (session start, minute value with origin) -> `:data-f` -> lens -> `GlucoseEntryService.importBatch` for every stored sensor minute ([D237](../journal.md)).
  Stored minutes of a slot are read back from `:data-f` before import, so its origin priority decides the shown value; `sourceRevision` is the import time in epoch milliseconds (a later import of the slot replaces the earlier one). A `:data-f` failure is logged once (`calibration.session_store_failed`, `calibration.reading_store_failed`) and skips that batch; an entry-service failure is logged once by the service itself; the next call still flows, cancellation is rethrown.
- `MeterOffsetLens` (pure, T08.3): `evaluate(check, minutes, now): MeterCheckVerdict` and `offsetAt(time, usedChecks): Double` (mg/dL, 0 when none applies; the newest check within 2 h after a minute blends its weighted offset with the value that applied before it, so later checks never start the fade from 0 and nothing adds; a 2 h gap has weight 0 and does not cover); `MeterOffsetCalibrationLens(usedChecks)` is the `CalibrationLens` over one session's used checks. `MeterCheckVerdict` is this module's own type, mirroring the `:data-f` `CheckVerdict` codes.
- `CalibrationCoordinator` (T08.9): `reconcile()` makes one pass over the open `ddiary` session; `run()` repeats it on every change of the session, its fingersticks (`GlucoseHistoryReadRepository.observeManualReadingsFrom` from the session start; no new `:diary` API), its `calibration_check` rows and the `CalibrationSetting` (on by default, observable; `:app-full` stores it in `SharedPreferences` file `calibration_settings`, key `enabled`, T10.43), and when a pending check turns final. A pass stores one `calibration_check` row per fingerstick (`pending` until 15 minutes after it, then the `MeterOffsetLens` verdict with `MeterOffsetMethod.VERSION`; every verdict stores the paired factory value and the rate it knows, `no_sensor_data` with null for what cannot be computed; a settled row is evaluated again only when the fingerstick's time or value changed; a row is written with the `:data-f` `upsertKeepingExclusion`, one transaction that keeps the stored exclusion, so an exclusion made during a pass is never lost; a deleted fingerstick's row is removed), builds the lens from the used, non-excluded checks (identity when none or when the setting is off) and hands it to the pipeline through `calibration` (lens and revision source). `CalibrationLens.apply` takes the minute's sensor serial; the lens is bound to the serial of the session its checks belong to and shows the factory value for any other serial, so a new sensor inherits nothing even before a pass has seen it; it also shows the factory value and logs `calibration.lens_failed` once if the lens throws. When the used set changed it re-imports, from the factory minutes in `:data-f`, the slots whose shown value differs between the old and the new set: from 2 hours before the earliest changed check to the first unchanged check after the latest changed one (else the newest stored minute); `sourceRevision` comes from one `RevisionSource` (`max(clock, last + 1)`) shared by the pipeline and the coordinator (`calibration`), so a later write always has a higher revision, even inside one millisecond. The first pass for a session in a process cannot know what Level A shows (a fingerstick or the setting may have changed while nothing ran), so it re-imports every slot of that session once with the current lens; later passes re-import only what changed. Failures are logged once per pass without values (`calibration.check_store_failed`, `calibration.reimport_failed`, `calibration.diary_read_failed`; an entry-service failure is logged by the service) and the next pass retries; cancellation is rethrown.

## Behavior & Invariants

1. **Scope:** only the open `ddiary` sensor session; a new sensor starts with no correction and inherits nothing (owner, [D205](../journal.md)).
2. **Checks:** every active Level A fingerstick (source `manual`) inside the open session counts by default; the user can exclude one on the sensor screen. Editing or deleting a fingerstick re-evaluates it.
3. **Pairing:** the factory minute nearest to the check time within ±5 minutes; none -> verdict `NoSensorData`.
4. **Rate guard:** the slope of a least-squares line through the factory minutes within ±15 minutes of the check; |slope| > 1.1 mg/dL/min -> `FastChange`. The verdict is therefore final 15 minutes after the check; until then it is `Pending`.
5. **Sanity:** |meter − factory| > 90 mg/dL -> `TooFar` (likely a strip or entry error).
6. **Offset:** an accepted check gives `meter − factory`, clamped to −60…+15 mg/dL. The upper bound is small because an upward correction can hide a low; the lower bound allows the clearly high factory readings the owner sees (lead, [D211](../journal.md)).
7. **Forward decay:** from the check on, the offset is multiplied by `0.5^(hours since check / 12)`; the next accepted check replaces it; nothing carries across sensors.
8. **Backward fade:** an accepted check also corrects the 2 hours before it, with the weight falling linearly from 1 at the check to 0 at 2 hours before; older values stay as written ([research 0008](../research/0008-libre2-meter-calibration-backtest.md): longer rewrites made the held-out checks worse, `observation`).
9. **Shown value:** Level A value = factory + offset at that minute, never below 1 mg/dL; plausibility follows [spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a). Each re-import raises `sourceRevision`, so the same external ID `libre2:<serial>:<sensorMinute>` is updated, never duplicated.
10. **Reversibility:** factory values stay in `:data-f`; excluding or deleting a check, or turning the setting off, re-imports every slot that check changed with the remaining correction (none when the setting is off).
11. **Pair log:** every check's verdict, paired factory value, rate and method version are stored in `:data-f` (T08.8), so the method can be backtested again on `ddiary`'s own data.
12. **No advice:** the lens never suggests when to check or what to do; texts state what was applied.

## Constraints

- Deterministic: the same checks and minutes give the same values; time comes from `Clock`.
- No logging of values, serials or check times; storage failures surface once as typed errors.
- Numbers above are constants of one `MeterOffsetMethod` version; changing one is a new version with its own backtest.

## Out of Scope

- Slope or multi-check fits, lag-shifted pairing, alarms, any use of the check in the forecast model.
