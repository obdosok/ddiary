# Module Spec: `:core:data` — Level A Storage Adapter

Level A KMP + SQLDelight module (`com.ddiary.data`) depending on `:diary`, `:core:domain`, and `:core:common`. See [docs/spec.md Sections 2.2, 3.1–3.3, 3.5, 5.1–5.2, 7.3](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [docs/architecture.md Sections 3.3, 4 & 5](../architecture.md#4-storage-principles-sqldelight--sqlite), and [ADR 0003](../adr/0003-storage.md).

## Why
- Provide local-first, offline-autonomous SQLite persistence via SQLDelight 2.x with fast in-memory JVM SQLite tests (`JdbcSqliteDriver`).
- Persist glucose, insulin, and activity data behind `:diary` repository ports, so the `:diary` entry services stay the single write path and sources never write to the database directly.
- Expose a reactive DB change stream so UI, `:platform:widget`, `:platform:watch-server`, and (`full`-only) `:insights`, `:model`, and `:forecast` react uniformly to writes.

## Schema & Tables (Level A SQLite File Only)
Every event table carries stream-ready columns:
- `id TEXT PRIMARY KEY` (client UUID from `IdGenerator`)
- `timestamp_utc_ms INTEGER NOT NULL`
- `utc_offset_sec INTEGER NOT NULL`
- `source TEXT NOT NULL` (`SourceId.value`)
- `external_id TEXT` (nullable; partial unique index on `(source, external_id)` where `external_id IS NOT NULL`)
- `source_revision INTEGER` (nullable; monotonic revision for revisioned sources such as `:ingest:local-events`)
- `updated_at_ms INTEGER NOT NULL`
- `deleted_at_ms INTEGER` (soft delete; `NULL` when active)

Planned Level A tables:
1. **`glucose_reading`**: canonical `mg_dl REAL NOT NULL`, `plausibility_status TEXT NOT NULL` (`OK | OUT_OF_RANGE | IMPLAUSIBLE | LO | HI`), optional `source_channel TEXT` (per-channel identifier from multi-channel sources, e.g. `libre_ble`, `xdrip_sgv`, `xdrip_broadcast`, `libre_nfc`, `xdrip_import`), optional source-provided `source_delta_mg_dl REAL` and `source_trend TEXT`.
2. **`insulin_dose`** (T04.9): `id`, catalog insulin reference `insulin_id`, `dose_units REAL NOT NULL`, `timestamp_utc_ms` plus `utc_offset_sec`, nullable `injection_site TEXT` (mapped to `InjectionSite?`), nullable `injection_side TEXT` (`LEFT | RIGHT`, mapped to `InjectionSide?`), `is_air_shot INTEGER NOT NULL DEFAULT 0`, and the stream-ready columns above. The category (`BOLUS | BASAL`) is derived by joining `insulin_catalog`. `SqlDelightInsulinRepository` saves one complete record per transaction and resolves a possible duplicate with a query joining the catalog: same category and dose, active row, `source IN ('manual','nfc')`, event time in the inclusive range, nearest to the anchor first. Imported priming records are stored with `is_air_shot = 1`; all calculations exclude priming shots by `is_air_shot` only.
3. **`meal`** and **`meal_component`**: `meal` holds stream-ready metadata, title/notes (`text`), the whole-meal portion factor, optional duration, an optional photo file reference (the file lives in private app storage and is deleted with the meal), optional `carbs_source TEXT` (`manual | preset | llm | anchor` or `NULL`), and optional `analysis_text TEXT` (opaque text; `NULL` when absent vs `""` when empty); `meal_component` references `meal_id` and stores name, unit code (open list), quantity, optional grams per unit, optional texture, dish mark, macro source, and per-unit `carbs_g`, `protein_g`, `fat_g`. **No stored `kcal` or meal totals** — totals and `kcal` are always computed in `:core:domain`. Manual and AI-created meals always have `>= 1` component and save/delete atomically; imported meals from `:ingest:local-events` without `carbs_g` may have `0` components (never fabricating `0 g`).
4. **`food_default`**: embedded default macros per standard unit (e.g., 1 egg, 1 slice of bread, 100 g of staple foods), optional texture and small/large grams where the source gives them, extensible by user/external lookups. Owned by T03.12 only.
4a. **`favourite`**: a pinned component or whole meal (kind, display name, and the component or meal payload to copy), with its order on the empty meal form ([spec 3.6](../spec.md#36-composer--level-a)).
5. **`request_cache`**: generic LLM-agnostic key-value request cache (`hash -> JSON payload`, TTL) in `:core:data`; wired to `:meal-ai`'s `MealAnalysisCache` port in composition roots so the user can recover recent estimates without re-calling external APIs ([spec 7.3](../spec.md#73-human-in-the-loop-request-persistence-and-iterative-refinement-level-a)).
6. **`activity_sample`**: physical activity records from Health Connect (metric type, value, start/end `EventTime`, provenance).
7. **`insulin_catalog`** (T04.18): `id`, `name`, `category` (`BOLUS | BASAL`), nullable verbatim timing text `onset`, `peak`, `total_duration`, `is_builtin`, and `catalog_order`. Seeded both on fresh creation and by the `1.sqm` migration with the ten built-ins from [spec 5.2](../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f): the five rapid bolus insulins with their timings exactly as stated there, then the five basal insulins (Lantus, Toujeo, Tresiba, Protaphane, Levemir) with null timings; custom insulins join in `T04.12`.
8. **`app_settings`**: single-row or key-value Level A settings (`display_unit`, `app_locale`, `default_injection_site TEXT` unset/`NULL` by default, custom injection sites list, basal schedule entries, watch-server port/enabled flag).
9. **`sync_cursor`**: per-source persisted sync state (`source TEXT PRIMARY KEY`, `cursor_value TEXT NOT NULL` e.g. `next_after`, `pinned_source_id TEXT` for source pinning in [ADR 0005](../adr/0005-local-companion-loopback-ingestion.md), `updated_at_ms INTEGER NOT NULL`).

## Public Entrypoints & Behavior
- **Repository adapters** (implementing `:diary` ports, [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)): `GlucoseRepository`, `InsulinCatalogRepository`, `InsulinRepository`, `MealRepository`, `ActivityRepository`, `SettingsRepository`, `FoodDefaultRepository`, `RequestCacheRepository`.
- **Insulin catalog read:** `InsulinCatalogRepository.observeEntries()` returns rows ordered by `catalog_order` ascending, then `id`, mapping `is_builtin` to the entry flag and keeping timings verbatim (or `null` when absent); observations run on the injected I/O dispatcher.
- **Insulin write and duplicate lookup:** `SqlDelightInsulinRepository` implements `InsulinRepository` (T04.9): `save` inserts a complete `InsulinRecord` inside a transaction; `findDuplicateInWindow` joins `insulin_catalog` for the category and returns the nearest active manual or NFC row with the same category and dose inside the inclusive timestamp range, ordered by distance to the anchor then event time and id; both run on the injected I/O dispatcher.
- **Edit reads and writes:** `SqlDelightGlucoseRepository` and `SqlDelightInsulinRepository` implement `findActiveById(id)` (one active row by id; soft-deleted rows return `null`) and `update` (updates the editable columns by `id` only while `deleted_at_ms IS NULL`, leaving `source`, `external_id`, `source_revision`, and `deleted_at_ms` untouched; glucose updates time, offset, value, status, and `updated_at_ms`; insulin also updates catalog id, dose, site, side, and air-shot). Both run on the injected I/O dispatcher; no schema change or migration is needed (T04.14).
- **Most recently used insulin of a type:** `SqlDelightInsulinRepository.latestInsulinIdOf(category)` returns the catalog id of the latest non-deleted, non-air-shot record of that category (joined through `insulin_catalog`) by `timestamp_utc_ms` descending, id as tie-break, or `null`; it runs on the injected I/O dispatcher and feeds `:diary`'s `ResolveDefaultInsulinUseCase` ([0004-diary.md](0004-diary.md)).
- **Visible insulin read:** `SqlDelightInsulinRepository.observeVisibleDoses()` returns active, non-air-shot rows (joined through `insulin_catalog` for the category) ordered by `timestamp_utc_ms` ascending, id as tie-break, mapping to `InsulinRecord`; it runs on the injected I/O dispatcher and feeds `:diary`'s observed Home read model ([0004-diary.md](0004-diary.md)).
- **History read queries:** glucose `selectVisibleFrom(from_utc_ms)` returns standard-visible rows (excludes `IMPLAUSIBLE` and soft-deleted) with `timestamp_utc_ms >= :from_utc_ms` and no upper bound, ordered by `timestamp_utc_ms` then `id`; `selectHasVisibleBefore(source, utc_epoch_ms)` counts standard-visible rows of that source strictly older than the bound. Insulin `selectDosesFrom(from_utc_ms)` joins `insulin_catalog` for the category and returns active rows (air shots kept, soft-deleted excluded) with `timestamp_utc_ms >= :from_utc_ms` and no upper bound, ordered by `timestamp_utc_ms` then `id`; `selectHasDosesBefore(utc_epoch_ms)` counts active rows (air shots kept) strictly older than the bound. `SqlDelightGlucoseRepository` and `SqlDelightInsulinRepository` expose these as `observeReadingsFrom`/`observeHasReadingsBefore` and `observeDosesFrom`/`observeHasDosesBefore`, all on the injected I/O dispatcher ([0004-diary.md](0004-diary.md)).
- **History indexes (schema v4):** migration `3.sqm` adds `glucose_reading_timestamp_utc_ms` on `glucose_reading(timestamp_utc_ms)` and `insulin_dose_timestamp_utc_ms` on `insulin_dose(timestamp_utc_ms)`; fresh databases create both indexes from the `.sq` schema, and `databases/4.db` is the verification snapshot (`HistoryIndexMigrationTest`, `verifyMigrations`).
- **Android entrypoint (`androidMain`):** `AndroidDatabaseFactory` builds the Level A database on `AndroidSqliteDriver` for composition roots (`T03.13`); `commonMain`/`jvmMain` stay Android-free.
- **Write behavior** (classification and validation live in `:diary`'s entry services):
  1. Persists the plausibility status it is given.
  2. Deduplicates and applies revisions by `(source, external_id)` when `external_id != null`: when `source_revision` is present, **higher revision wins** (updates existing row in place; stale/equal revisions are ignored) and `deleted: true` applies a soft delete (`deleted_at_ms`) while retaining `source_revision`; otherwise performs idempotent insert/ignore.
  3. Writes inside a transaction and emits a change notification on the reactive stream.
- **Plausibility query contract:** standard chart/analytics queries return `OK`, `OUT_OF_RANGE`, `LO`, and `HI` readings and **exclude** `IMPLAUSIBLE` (and soft-deleted rows); audit queries can still read `IMPLAUSIBLE` and soft-deleted rows (`T03.11`).
- **Reactive DB change stream:** `Flow<DataChangeEvent>` emitting typed change notifications (glucose, insulin, meal, activity, settings) after committed writes.

## Constraints
- **Zero Level B or Level F tables or columns:** calibration points, sensor sessions, unexplained rises, target thresholds, and model snapshots never live in `:core:data` ([ADR 0003](../adr/0003-storage.md)).
- **SQLDelight 2.x compatibility:** verified first in the `T03.1` spike against Kotlin `2.4.21`; `verifyMigrations` compares the v1 `.sq` schema against the committed `databases/1.db` snapshot (derive-from-migrations mode registers no verification task; [journal D100](../journal.md)).
- **No health data logging** and no direct system clock calls (uses injected `Clock` and `IdGenerator` from `:core:common`).

## Out of Scope
- Cross-source glucose deduplication priority/time window (blocked on [architecture 7.1](../architecture.md#7-open-questions), tracked in `T03.6`).
- Level F storage (`:data-f`, C08).
- SQLCipher encryption driver wiring (deferred until Android app packaging).
