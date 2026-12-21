# Module Spec: `:data-f` — Level F Database

Level F KMP module, `full` only (`com.ddiary.dataf`). See [docs/architecture.md 4](../architecture.md#4-storage-principles-sqldelight--sqlite), [ADR 0003](../adr/0003-storage.md), and [ADR 0011](../adr/0011-direct-libre2-reading-with-oop2.md).

## Why

- Keep sensor sessions and raw sensor values in their own SQLite file, never in Level A tables, so the factory values stay available for calibration and the later model, and every calibrated Level A value can be recomputed.

## Public Types & Entrypoints

- `LevelFDatabase` (SQLDelight, file `ddiary-f.db`), with an `androidMain` driver factory as in `:core:data` ([ADR 0003 amendment](../adr/0003-storage.md#consequences)).
- `SensorSessionRepository`: `startOrResume(serial, family, startedAt)`, `updateState(serial, state, at)`, `end(serial, at)`, `observeCurrent()`, `findBySerial(serial)`.
- `SensorReadingRepository`: `upsertAll(serial, readings)` (idempotent), `readBetween(serial, from, to)` (one-shot range read), `latest(serial)`.
- `LevelFStorageException(reason)`: the typed storage failure (`DATABASE_FAILURE`, `UNKNOWN_SESSION`, `UNKNOWN_CHECK`); repositories wrap any SQLite error once, never the cancellation, and never put a serial or a value in the message.
- Implementations `SqlDelightSensorSessionRepository` and `SqlDelightSensorReadingRepository` live in this module (no port module); `AndroidLevelFDatabaseFactory` creates `ddiary-f.db`.

## Behavior & Invariants

1. **`sensor_session`:** `id` (client UUID), `serial` (unique), `family`, `started_at_ms` (from the sensor's age), `ended_at_ms` (nullable), `state`, `utc_offset_sec`, `updated_at_ms`. Starting a new serial ends the open session in the same transaction; at most one session is open.
   `startOrResume` of a known serial returns it unchanged (an ended session is never reopened); a new session starts in state `started`, and `family` and `state` are opaque codes owned by `:cgm-direct`. A partial unique index on `ended_at_ms IS NULL` enforces one open session in the database too. `ended_at_ms` has no offset column of its own.
2. **`sensor_reading`:** one row per sensor minute: `session_id`, `sensor_minute`, `timestamp_utc_ms`, `utc_offset_sec`, `factory_mg_dl` (REAL, as OOP2 reported it, never rounded for display), `origin` (`ble`, `nfc_trend`, `nfc_history`), `updated_at_ms`; unique `(session_id, sensor_minute)`; index `(session_id, timestamp_utc_ms)`.
3. **Upsert:** a value from `ble` wins over `nfc_trend`, which wins over `nfc_history`, for the same minute; an equal or lower origin never overwrites; `upsertAll` runs in one transaction.
   `readBetween` returns `from <= timestamp_utc_ms < to`, oldest first; `latest` is the newest timestamp. `upsertAll` inserts missing minutes and overwrites an existing one only from a strictly higher origin; `updated_at_ms` comes from the injected `Clock`.
3a. **`calibration_check` (Glucometer Calibration epic, T08.8, migration 2):** one row per Level A fingerstick inside a session: `glucose_record_id` (unique), `session_id`, `checked_at_ms`, `meter_mg_dl`, `factory_mg_dl` (nullable), `rate_mg_dl_per_min` (nullable), `verdict` (`pending`, `used`, `fast_change`, `no_sensor_data`, `too_far`), `excluded` (0/1), `offset_mg_dl` (nullable, after the clamp), `method_version`, `updated_at_ms`; index `(session_id, checked_at_ms)`. Rules: [`:calibration` module spec](0010-calibration.md).
3b. **`model_profile` and `manual_insulin_timing` (Physiological Model epic, T08.24, migration 3):** `model_profile` is one row (`id` = 1): `body_weight_kg` (REAL, nullable, 20–300), `manual_isf_mg_dl_per_u` and `manual_carb_factor_mg_dl_per_g` (REAL, nullable, positive), `updated_at_ms`; `manual_insulin_timing` has one row per insulin catalog id: `insulin_id` (primary key), `peak_minutes`, `duration_minutes` (REAL, `0 < peak < duration / 2`), `updated_at_ms`. `ModelProfileRepository`: `observe()` (the row, or all nulls before the first write), `setBodyWeight(kg?)`, `setManualIsf(value?)`, `setManualCarbFactor(value?)`, `observeManualTimings()`, `setManualTiming(insulinId, peak, duration)`, `clearManualTiming(insulinId)`; null clears a value; invalid values throw `IllegalArgumentException` before SQLite and write nothing; `SqlDelightModelProfileRepository(database, clock, ioDispatcher = Dispatchers.Default)`; `updated_at_ms` from the injected `Clock` ([spec 0011](0011-model.md), [D298](../journal.md)). T08.35 adds three nullable REAL columns to `model_profile` in `3.sqm` (schema version 4; the table is rebuilt so a migrated and a fresh database have the same columns and checks): `manual_pool_kcal_per_hour` and `manual_liquid_kcal_per_hour` (positive) and `manual_solid_lag_minutes` (not negative, 0 allowed), with `setManualPoolKcalPerHour(value?)`, `setManualLiquidKcalPerHour(value?)` and `setManualSolidLagMinutes(value?)` on the repository and `ModelProfile.manualPoolKcalPerHour`, `manualLiquidKcalPerHour`, `manualSolidLagMinutes`; the screen's whole-number bounds are in [UI spec 0019](ui/0019-model-parameters.md).
4. **Isolation:** no table or query of `:core:data`; Level A data is read only through `:diary` ports by `:calibration` and later `:model`.
5. **Migrations:** numbered SQLDelight migrations verified by `verifySqlDelightMigration`, owned by the model lead from 2026-12-20 (program plan, [D385](../journal.md)); before that the libre2 lead.
6. **Retention:** unlimited, as Level A glucose ([spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a)); backup coordination of the two files stays [D51](../journal.md).

## Constraints

- Glucose stored in canonical mg/dL; times as UTC ms plus offset seconds.
- No logging of values or serials; storage failures surface as typed errors.

## Out of Scope

- Calibration points (Glucometer Calibration epic), unexplained-rise events and model snapshots (their epics), transport state of `:cgm-direct` (ADR 0011 Section 5).
