# Module Spec: `:diary` — Level A Diary Use-Cases, History & Data Hygiene

Level A KMP module (`com.ddiary.diary`) depending only on `:core:domain` and `:core:common`, not on `:core:data` ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). See [docs/spec.md Sections 3.1–3.3, 4 & 5.1–5.2](../spec.md#31-insulin-bolus-basal-and-nfc-smart-pens-level-a) and [docs/architecture.md Sections 2.2 & 3.2](../architecture.md#32-data-hygiene-implausible-glucose--air-shots-level-a).

## Why
- Centralize all Level A user workflows (manual logging, NFC pen import processing, automatic air-shot hygiene, 7-day paginated history and search, record editing, quick time shifts, repeat meal, insulin catalog, and basal reminders) in testable, platform-independent KMP use-cases.
- Keep Level A diary logic completely free of Level B/F interpretation while providing clean extension hooks (once architecture 7.4 is resolved) for `:app-full` to merge Level F events.

## Public Use-Cases & Behavior (`com.ddiary.diary`)

### 1. Manual Logging (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService`)
- **Manual glucose:** validates the input and `EventTime`, classifies it, requires explicit confirmation for `OUT_OF_RANGE`, writes the caller-provided `SourceId` (manual entry passes `SourceId.MANUAL`), and writes through `GlucoseRepository`.
- **Write-path records:** `GlucoseInput` (source-neutral input, including provenance and the confirmation flag) and `GlucoseReading` (persisted reading with classification and provenance) are declared in `:diary` behind `GlucoseRepository` (`T04.8`, [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)).
- **Manual insulin:** validates `InsulinUnits`, `EventTime`, insulin catalog ID, optional `InjectionSite?`, and `isAirShot` flag; writes with `SourceId.MANUAL`.
- **Manual / composite meal:** validates `>= 1` `MealComponent`, computes deterministic `kcal` via `:core:domain`, writes meal + components atomically.

### 2. NFC Smart-Pen Import (`ImportNfcInsulinUseCase`)
- Processes incoming pen records from `:platform:nfc-pen` (`SourceId.NFC_PEN`, deterministic `externalId` from pen ID + timestamp + dose).
- Reads `default_injection_site` from `SettingsRepository`: if configured, assigns it to imported records; otherwise stores `injection_site = null` ([spec 3.1.1](../spec.md#311-record-fields-level-a)).
- Deduplicates repeated pen scans via `InsulinEntryService` and `(source, external_id)` upsert behind `InsulinRepository`.

### 3. Automatic Air-Shot Detection (`AirShotDetector` — Level A Data Hygiene)
- Inspects small bolus doses (`0.5–1.0 U`, single or sequence) occurring within a configurable time window before a main injection (`>= 2.0 U`) ([spec 3.1.3](../spec.md#313-air-shot--priming-handling-level-a--data-hygiene)).
- Saves all doses to the database (never silently drops dispensed insulin) and marks qualifying priming doses with `isAirShot = true`.
- Exposes `ToggleAirShotUseCase` so the user can manually override `isAirShot` on any insulin record (NFC or manual).
- *Note:* the default detection time window constant is an open question ([spec Section 10.5](../spec.md#10-open-questions-for-the-next-iteration)); `AirShotDetector` accepts the window as an explicit parameter.

### 4. History Feed, Pagination, Search & Actions (`GetHistoryPageUseCase`, `SearchHistoryUseCase`, `EditRecordUseCase`, `ShiftRecordTimeUseCase`, `RepeatMealUseCase`)
- **7-day pagination:** default window loads the last 7 days from `Clock.nowUtcEpochMs()`; scrolling earlier loads previous 7-day pages through `:diary` repository ports.
- **Search:** filters Level A records by meal description/component names and event type.
- **Editing:** supports editing any saved record — including editing or clearing `InjectionSite`, toggling `isAirShot`, and editing meal components/macros (recomputing `kcal` deterministically).
- **Quick time shift:** shifts a record's `EventTime` by `±10 min` or `±30 min` while preserving its UTC offset.
- **Repeat meal:** clones an existing meal's components at the current `EventTime` (`Clock`) with an optional portion scaling factor, recomputing macros and `kcal` deterministically.

### 5. Insulin Catalog, Custom Injection Sites & Basal Reminder (`InsulinCatalogUseCase`, `BasalReminderUseCase`)
- Seeds the 5 default rapid insulins (Fiasp, Lyumjev, NovoRapid, Humalog, Apidra) and supports basal insulins, custom insulins, custom injection sites (including lipodystrophy zones), and the optional NFC default injection site ([spec 5.2](../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f)).
- **Basal reminder state:** supports 1× or 2× daily schedules; evaluates from `Clock` whether a scheduled dose is within the 1-hour pre-window and unconfirmed (no basal record logged manually or via NFC for that window), exposing a pinned reminder state until confirmed ([spec 3.1.4](../spec.md#314-basal-insulin-and-persistent-reminder-button-level-a)).

### 6. Read Entry Point (`ObserveGlucoseReadingsUseCase`)
- Returns `GlucoseRepository`'s standard observation unchanged (never the audit one) for the UI and read surfaces. Ordering (event time ascending, id as tie-break) and visibility (`IMPLAUSIBLE` and soft-deleted rows hidden) are the repository port's contract ([0003-core-data.md](0003-core-data.md); `T03.11`).

## Constraints
- Pure KMP Level A module: zero Android imports, zero Level B/F dependencies, zero system clock calls (uses `Clock` from `:core:common`), zero health-data logging.

## Out of Scope
- Merging Level F events (unexplained rises) into history and search — blocked on [architecture 7.4](../architecture.md#7-open-questions) (`T04.7`).
- Level B analytics or Level F calibration flags (`:insights`, `:data-f`, `:calibration`).
- Android notifications/UI rendering (`:ui-core`, `:app-*`).
