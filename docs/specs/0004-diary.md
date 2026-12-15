# Module Spec: `:diary` — Level A Diary Use-Cases, History & Data Hygiene

Level A KMP module (`com.ddiary.diary`) depending only on `:core:domain` and `:core:common`, not on `:core:data` ([ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). See [docs/spec.md Sections 3.1–3.3, 4 & 5.1–5.2](../spec.md#31-insulin-bolus-basal-and-nfc-smart-pens-level-a) and [docs/architecture.md Sections 2.2 & 3.2](../architecture.md#32-data-hygiene-implausible-glucose--air-shots-level-a).

## Why
- Centralize all Level A user workflows (manual logging, NFC pen import processing, automatic air-shot hygiene, 7-day paginated history and search, record editing, quick time shifts, repeat meal, insulin catalog, and basal reminders) in testable, platform-independent KMP use-cases.
- Keep Level A diary logic completely free of Level B/F interpretation while providing clean extension hooks (once architecture 7.4 is resolved) for `:app-full` to merge Level F events.

## Public Use-Cases & Behavior (`com.ddiary.diary`)

### 1. Manual Logging (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService`)
- **Manual glucose:** validates the input and `EventTime`, classifies it, requires explicit confirmation for `OUT_OF_RANGE`, writes the caller-provided `SourceId` (manual entry passes `SourceId.MANUAL`), and writes through `GlucoseRepository`.
- **Write-path records:** `GlucoseInput` (source-neutral input, including provenance and the confirmation flag) and `GlucoseReading` (persisted reading with classification and provenance) are declared in `:diary` behind `GlucoseRepository` (`T04.8`, [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)).
- **Manual insulin:** `InsulinInput`, `InsulinRecord`, and `InsulinRepository` are declared in `:diary` behind `InsulinEntryService` (T04.9, [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). The service validates a finite dose greater than 0 (`INSULIN_UNITS`), an `EventTime` not later than `Clock` now (`EVENT_TIME`), the insulin id against the catalog (`INSULIN_ID`), a side only when a site is present (`INJECTION_SIDE`), and refuses `isAirShot = true` on a new manual record (`AIR_SHOT`; automatic sources may set it). It derives the category from the catalog and writes with the caller's `SourceId` (manual entry passes `SourceId.MANUAL`). A **new** manual record with the same category and dose as an existing active manual or NFC record whose event time is within 45 minutes in either direction — `|Δt| ≤ 45 min`, inclusive — returns `InsulinRecordResult.PossibleDuplicate` with the existing record (time, dose, category, source) and writes nothing; it is saved only when the caller retries with `duplicateConfirmed = true`. Edits and imports are not checked, and air shots are not excluded because the spec does not say they are ([spec 3.1.4](../spec.md#314-basal-insulin-and-persistent-reminder-button-level-a)). Write failures are logged once as `diary.insulin_write_failed` with the caller's `TraceId` and no health data, and surface as `DomainError.Storage`.
- **New-record time:** a new record is never later than `Clock` now.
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

### 4. History Feed, Pagination, Search & Actions (`ObserveHistoryUseCase`, `SearchHistoryUseCase`, `EditRecordUseCase`, `ShiftRecordTimeUseCase`, `RepeatMealUseCase`)
- **7-day pagination (`ObserveHistoryUseCase`):** `observe(loadedPages: Flow<Int>)` anchors the page start at `Clock.nowUtcEpochMs()` when observation starts; for page count N (at least 1) it reads each record from `start - N * 7 days` onward with no upper bound, so a record saved or edited to a later time while History is open appears reactively on the first page (the anchored page start does not slide). The feed merges manual glucose readings (`SourceId.MANUAL`) and active insulin doses (air shots included) newest first by UTC instant, id descending, then groups them by each record's own local day; sensor readings stay off History. `hasMore` is true while any record is strictly older than the page start, so incrementing `loadedPages` adds the previous 7 days until nothing older exists.
- **History repository ports:** `GlucoseRepository.observeReadingsFrom(fromUtcEpochMs)` returns standard-visible readings (hides `IMPLAUSIBLE` and soft-deleted rows) whose instant is at or after `fromUtcEpochMs`, with no upper bound, ordered by event time ascending then id; `GlucoseRepository.observeHasReadingsBefore(source, utcEpochMs)` reports whether a visible reading from that source is strictly older than `utcEpochMs` (History passes `SourceId.MANUAL`). `InsulinRepository.observeDosesFrom(fromUtcEpochMs)` returns active doses whose instant is at or after `fromUtcEpochMs`, with no upper bound, keeping air shots and hiding soft-deleted rows, ordered by event time ascending then id; `InsulinRepository.observeHasDosesBefore(utcEpochMs)` reports whether any active dose (air shots included) is strictly older than `utcEpochMs` ([0003-core-data.md](0003-core-data.md)).
- **Search:** filters Level A records by meal description/component names and event type.
- **Editing:** supports editing any saved record — including editing or clearing `InjectionSite`, toggling `isAirShot`, and editing meal components/macros (recomputing `kcal` deterministically).
- **Quick time shift:** shifts a record's `EventTime` by `±10 min` or `±30 min` while preserving its UTC offset.
- **Repeat meal:** clones an existing meal's components and portion factor at the current `EventTime` (`Clock`), never the photo, recomputing macros and `kcal` deterministically.
- **History contents:** events and manual glucose readings only; continuous sensor readings stay on the chart ([spec 4.1](../spec.md#41-display-and-data-loading-level-a)).
- **Delete, restore, and undo:** delete is a soft delete; `RestoreRecordUseCase` clears it for the delete "Undo"; the Save "Undo" deletes a new record or writes back the previous values of an edited one.
- **Suggestions:** `SuggestMealsUseCase` searches past meals (a pick copies every component) and past components by name, then the food library through `FoodDefaultsSource`.
- **Favourites:** pin, unpin, reorder, and list favourite components and meals ([spec 3.6](../spec.md#36-composer--level-a)).
- **Home read model:** `ObserveHomeUseCase` observes the standard glucose observation and `InsulinRepository.observeVisibleDoses()` (active, non-air-shot doses) and emits a `HomeReadModel`: the latest manual glucose reading before EP03, last insulin with its event time, the 24-hour insulin total, and the three latest records across manual glucose and active non-air-shot insulin ordered newest first by UTC instant (id descending tie-break). Soft-deleted rows and air shots are excluded; the latest meal joins in EP02b (D125).
- **24-hour insulin window:** closed at both ends, `[now - 24 h, now]` from `Clock`: a dose exactly 24:00:00 before `now` and a dose at `now` are included; a dose earlier than `now - 24 h` or later than `now` is excluded. The total is a plain decimal sum of the included doses without floating-point drift on display; it is a display, not an assessment ([D118](../journal.md), [spec 2.5](../spec.md#25-home-screen-and-navigation-mixed-levels-a-b-f)).

### 5. Insulin Catalog, Custom Injection Sites & Basal Reminder (`ObserveInsulinCatalogUseCase`, `ResolveDefaultInsulinUseCase`, `BasalReminderUseCase`)
- **Catalog read path:** `InsulinCatalogRepository.observeEntries()` and `ObserveInsulinCatalogUseCase` list catalog entries in stable catalog order (as [spec 5.2](../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f) lists them), with category (bolus or basal), stated timings, and built-in flag. The catalog entry type lives in `:core:domain` ([0001-core-domain.md](0001-core-domain.md), [T04.18](../tasks/C04/T04.18-insulin-catalog-storage-and-defaults.md)).
- **Default insulin of a type:** `ResolveDefaultInsulinUseCase` returns the insulin the form opens on ([UI spec 0002](ui/0002-manual-insulin-logging.md)): the most recently used insulin of that type when it is still in the catalog, otherwise the first built-in of that type in catalog order, otherwise the first entry of that type, otherwise nothing. "Most recently used" is `InsulinRepository.latestInsulinIdOf(category)`, the latest non-deleted insulin record of the type by event time, air shots excluded; the catalog check stays in `:diary` so `:core:data` owns only the read.
- `:core:data` pre-populates the 5 default rapid insulins (Fiasp, Lyumjev, NovoRapid, Humalog, Apidra) and the 5 named basal insulins (Lantus, Toujeo, Tresiba, Protaphane, Levemir); `:diary` supports custom insulins, custom injection sites (including lipodystrophy zones), and the optional NFC default injection site ([spec 5.2](../spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f)).
- **Basal reminder state:** supports 1× or 2× daily schedules; evaluates from `Clock` whether a scheduled dose is within the 1-hour pre-window and unconfirmed (no basal record logged manually or via NFC for that window), exposing a pinned reminder state per scheduled dose from 1 hour before it until a basal dose is logged for that window, then no reminder until the next window ([spec 3.1.4](../spec.md#314-basal-insulin-and-persistent-reminder-button-level-a)).

### 6. Read Entry Point (`ObserveGlucoseReadingsUseCase`)
- Returns `GlucoseRepository`'s standard observation unchanged (never the audit one) for the UI and read surfaces. Ordering (event time ascending, id as tie-break) and visibility (`IMPLAUSIBLE` and soft-deleted rows hidden) are the repository port's contract ([0003-core-data.md](0003-core-data.md); `T03.11`).

### 7. Display Unit Setting (`SettingsRepository`, `ObserveDisplayUnitUseCase`, `UpdateDisplayUnitUseCase`)
- **Display unit:** `SettingsRepository` persists the single `user_settings.display_unit` value; `ObserveDisplayUnitUseCase` observes it as `Flow<DisplayUnit>`, and `UpdateDisplayUnitUseCase` writes it with the caller's `TraceId`. A failed write is logged once as `diary.setting_write_failed` with the redacted error and no values, and surfaces as `DomainError.Storage` ([0003-core-data.md](0003-core-data.md); [UI spec 0005](ui/0005-settings-and-basal-reminder.md)).

## Constraints
- Pure KMP Level A module: zero Android imports, zero Level B/F dependencies, zero system clock calls (uses `Clock` from `:core:common`), zero health-data logging.

## Out of Scope
- Merging Level F events (unexplained rises) into history and search — blocked on [architecture 7.4](../architecture.md#7-open-questions) (`T04.7`).
- Level B analytics or Level F calibration flags (`:insights`, `:data-f`, `:calibration`).
- Android notifications/UI rendering (`:ui-core`, `:app-*`).
