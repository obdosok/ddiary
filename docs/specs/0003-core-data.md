# Module Spec: `:core:data` — Level A Storage & Single Write Path

Level A KMP + SQLDelight module (`com.ddiary.data`) depending only on `:core:domain`. See [docs/spec.md Sections 2.2, 3.1–3.3, 3.5, 5.1–5.2, 7.3](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [docs/architecture.md Sections 3.3, 4 & 5](../architecture.md#4-storage-principles-sqldelight--sqlite), and [ADR 0003](../adr/0003-storage.md).

## Why
- Provide local-first, offline-autonomous SQLite persistence via SQLDelight 2.x with fast in-memory JVM SQLite tests (`JdbcSqliteDriver`).
- Route all glucose, insulin, and activity ingestion through a single validation and deduplication write path so sources never write to the database directly.
- Expose a reactive DB change stream so UI, `:platform:widget`, `:platform:watch-server`, and (`full`-only) `:insights`, `:model`, and `:forecast` react uniformly to writes.

## Schema & Tables (Level A SQLite File Only)
Every event table carries stream-ready columns:
- `id TEXT PRIMARY KEY` (client UUID from `IdGenerator`)
- `timestamp_utc_ms INTEGER NOT NULL`
- `utc_offset_sec INTEGER NOT NULL`
- `source TEXT NOT NULL` (`SourceId.value`)
- `external_id TEXT` (nullable; partial unique index on `(source, external_id)` where `external_id IS NOT NULL`)
- `updated_at_ms INTEGER NOT NULL`
- `deleted_at_ms INTEGER` (soft delete; `NULL` when active)

Planned Level A tables:
1. **`glucose_reading`**: canonical `mg_dl REAL NOT NULL`, `plausibility_status TEXT NOT NULL` (`OK | IMPLAUSIBLE | LO | HI`), optional source-provided `source_delta_mg_dl REAL` and `source_trend TEXT`.
2. **`insulin_record`**: `insulin_type_id TEXT NOT NULL`, `category TEXT NOT NULL` (`BOLUS | BASAL`), `dose_units REAL NOT NULL`, `injection_site TEXT` (nullable, mapped to `InjectionSite?`), `is_air_shot INTEGER NOT NULL DEFAULT 0`.
3. **`meal`** and **`meal_component`**: `meal` holds stream-ready metadata, title/notes, and portion scale; `meal_component` references `meal_id` and stores name, unit kind (natural unit or per-100 g), quantity, and per-unit `carbs_g`, `protein_g`, `fat_g`. **No stored `kcal` or meal totals** — totals and `kcal` are always computed in `:core:domain`. A meal always has `>= 1` component and saves/deletes atomically.
4. **`food_default`**: embedded default macros per standard unit (e.g., 1 egg, 1 slice of bread, 100 g of staple foods), extensible by user/external lookups.
5. **`llm_request_cache`**: persisted meal-AI request metadata (photo hash/reference, text prompt, locale) and raw validated draft JSON so the user can recover recent estimates without re-calling the LLM API ([spec 7.3](../spec.md#73-human-in-the-loop-request-persistence-and-iterative-refinement-level-a)).
6. **`activity_sample`**: physical activity records from Health Connect (metric type, value, start/end `EventTime`, provenance).
7. **`insulin_catalog_entry`**: pre-populated 5 rapid insulins + basal insulins + user-defined custom insulins (name, category, manufacturer/manual onset, peak, DIA).
8. **`app_settings`**: single-row or key-value Level A settings (`display_unit`, `app_locale`, `default_injection_site TEXT` unset/`NULL` by default, custom injection sites list, basal schedule entries, watch-server port/enabled flag).

## Public Entrypoints & Behavior
- **Repositories:** `GlucoseRepository`, `InsulinRepository`, `MealRepository`, `ActivityRepository`, `SettingsRepository`, `FoodDefaultRepository`, `LlmRequestCacheRepository`.
- **Single write path (`IngestionWritePipeline`):**
  1. Accepts raw readings from `PullSource` / `PushSource` adapters or manual entry.
  2. Classifies glucose readings via `classifyGlucosePlausibility` (`:core:domain`).
  3. Deduplicates by `(source, external_id)` when `external_id != null` (idempotent upsert/ignore).
  4. Writes inside a transaction and emits a change notification on the reactive stream.
- **Plausibility query contract:** standard chart/analytics queries return `OK`, `LO`, and `HI` readings and **exclude** `IMPLAUSIBLE` (and soft-deleted rows); audit queries can still read `IMPLAUSIBLE`.
- **Reactive DB change stream:** `Flow<DataChangeEvent>` emitting typed change notifications (glucose, insulin, meal, activity, settings) after committed writes.

## Constraints
- **Zero Level B or Level F tables or columns:** calibration points, sensor sessions, unexplained rises, target thresholds, and model snapshots never live in `:core:data` ([ADR 0003](../adr/0003-storage.md)).
- **SQLDelight 2.x compatibility:** verified first in the `T03.1` spike against Kotlin `2.3.0`; `verifyMigrations` wired once migrations exist.
- **No health data logging** and no direct system clock calls (uses injected `Clock` and `IdGenerator` from `:core:domain`).

## Out of Scope
- Cross-source glucose deduplication priority/time window (blocked on [architecture 7.1](../architecture.md#7-open-questions), tracked in `T03.6`).
- Level F storage (`:data-f`, C08).
- SQLCipher encryption driver wiring (deferred until Android app packaging).
