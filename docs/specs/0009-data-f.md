# Module Spec: `:data-f` — Level F Database

Level F KMP module, `full` only (`com.ddiary.dataf`). See [docs/architecture.md 4](../architecture.md#4-storage-principles-sqldelight--sqlite), [ADR 0003](../adr/0003-storage.md), and [ADR 0010](../adr/0010-direct-libre2-reading-with-oop2.md).

## Why

- Keep sensor sessions and raw sensor values in their own SQLite file, never in Level A tables, so the factory values stay available for calibration and the later model, and every calibrated Level A value can be recomputed.

## Public Types & Entrypoints

- `LevelFDatabase` (SQLDelight, file `ddiary-f.db`), with an `androidMain` driver factory as in `:core:data` ([ADR 0003 amendment](../adr/0003-storage.md#consequences)).
- `SensorSessionRepository`: `startOrResume(serial, family, startedAt)`, `updateState(serial, state, at)`, `end(serial, at)`, `observeCurrent()`, `findBySerial(serial)`.
- `SensorReadingRepository`: `upsertAll(serial, readings)` (idempotent), `readBetween(serial, from, to)` (one-shot range read), `latest(serial)`.

## Behavior & Invariants

1. **`sensor_session`:** `id` (client UUID), `serial` (unique), `family`, `started_at_ms` (from the sensor's age), `ended_at_ms` (nullable), `state`, `utc_offset_sec`, `updated_at_ms`. Starting a new serial ends the open session in the same transaction; at most one session is open.
2. **`sensor_reading`:** one row per sensor minute: `session_id`, `sensor_minute`, `timestamp_utc_ms`, `utc_offset_sec`, `factory_mg_dl` (REAL, as OOP2 reported it, never rounded for display), `origin` (`ble`, `nfc_trend`, `nfc_history`), `updated_at_ms`; unique `(session_id, sensor_minute)`; index `(session_id, timestamp_utc_ms)`.
3. **Upsert:** a value from `ble` wins over `nfc_trend`, which wins over `nfc_history`, for the same minute; an equal or lower origin never overwrites; `upsertAll` runs in one transaction.
4. **Isolation:** no table or query of `:core:data`; Level A data is read only through `:diary` ports by `:calibration` and later `:model`.
5. **Migrations:** numbered SQLDelight migrations verified by `verifySqlDelightMigration`, owned by the libre2 lead in this period.
6. **Retention:** unlimited, as Level A glucose ([spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a)); backup coordination of the two files stays [D51](../journal.md).

## Constraints

- Glucose stored in canonical mg/dL; times as UTC ms plus offset seconds.
- No logging of values or serials; storage failures surface as typed errors.

## Out of Scope

- Calibration points (Glucometer Calibration epic), unexplained-rise events and model snapshots (their epics), transport state of `:cgm-direct` (ADR 0010 Section 5).
