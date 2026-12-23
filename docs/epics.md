# Feature Epics & Delivery Order (`ddiary`)

Single source of truth for vertical feature delivery order and epic-to-task membership. Functional requirements live in [docs/spec.md](spec.md), architectural components (`C01`–`C11`) and module boundaries live in [docs/architecture.md](architecture.md#24-components-and-module-mapping), decisions in [docs/adr/](adr/), security boundaries in [docs/security/threat-model.md](security/threat-model.md), and individual task definitions and status in [docs/tasks/](tasks/).

**Delivery order:** EP01 (done) → EP02a → EP03 → EP02b → EP04 → then the owner's priority ([D189](journal.md)): Direct CGM (Libre 2) → Glucometer Calibration → Widget & Watch Server → NFC Smart Pen → Physiological Model → Forecast, What-if & Predictive Alerts → Activity → EP05 analytics, the last four led by one program lead and run in parallel where independent ([D385](journal.md)); Additional Level A Sources stay later. Independent epics run in parallel streams; diapilot History Import and Meals Follow-ups take a free stream. The Level F model comes after real CGM data exists ([D123](journal.md)).

`docs/epics.md` is the **only** place that lists tasks per epic. Task status lives **only** in each task file under `docs/tasks/<component>/`, never here. See [docs/tasks/README.md](tasks/README.md) for the Definition of Ready and slicing rules.

---

## Epic Rules & Lifecycle

- **What an epic is:** A closable vertical feature cutting across architectural components that ends with an installable app on the owner's phone and a manual acceptance scenario.
- **Status:** `open | in progress | done | won't fix`. An epic becomes `done` only when the owner has installed the APK on their phone, run the acceptance scenario, and recorded the result here and in [docs/journal.md](journal.md). **A `done` epic is never reopened.**
- **After an epic is `done`:**
  - Work touching several components that needs its own phone acceptance → **new epic** with `Related:` pointing to the old epic.
  - A small change in one component → task with `Epic: none` and `Related:` pointing to the epic.
  - A bug in a delivered feature → task with `Epic: none` (or the current epic if found during its acceptance).
- **Non-epic work (`Epic: none`):** Bugs, tech debt, harness improvements, and small single-component changes do not require an epic and set `Epic: none` in their task file.
- **Labels:** Fixed journal tags from [docs/journal.md](journal.md) (`[process]`, `[editions]`, `[storage]`, `[domain]`, `[ingestion]`, `[insulin]`, `[meals-ai]`, `[forecast]`, `[alerts]`, `[analytics]`).
- **Epic decomposition workflow:**
  1. Design the epic first (goal, components touched, phone acceptance scenario).
  2. The planner breaks the epic into ordered tasks following the vertical slicing rule in [docs/tasks/README.md](tasks/README.md#task-slicing-and-component-rules), reading the nested `AGENTS.md` of every touched component.
  3. Tasks of an epic become `ready` only **after the owner approves the breakdown** (and each task satisfies the Definition of Ready).

---

## EP01 — Walking Skeleton

- **Status:** done
- **Goal:** Build and install `:app-store` on the owner's phone with one end-to-end vertical slice: manually enter a glucose value and see it in the list, passing through every layer (`:core:domain` → glucose table in `:core:data` → `:diary` use-case → `:ui-core` screen → `:app-store`). Includes the Gradle edition fitness check (`T02.2`) and an APK build step in `node scripts/check.js` and CI.
- **Components touched:** `C01`, `C02`, `C03`, `C04`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Build `:app-store` APK via `node scripts/check.js` / Gradle, install on the owner's phone (`adb install` or copying the APK), launch the app, enter a manual glucose value, verify it appears in the list, restart the app, and confirm the reading persists from local SQLite.
- **Acceptance result:** passed 2026-12-14 on the owner's phone (Android 16, debug build of `main` at 0a4953c): the reading was saved, listed and kept after restart; status-bar overlap filed as [T10.21](tasks/C10/T10.21-manual-glucose-screen-status-bar-inset.md) ([D112](journal.md)).
- **Tasks (delivery order):**

  **Delivered**

  1. [T02.2](tasks/C02/T02.2-gradle-edition-boundary-fitness-check.md) — Add Gradle edition-boundary fitness check
  2. [T01.13](tasks/C01/T01.13-extract-core-common-module.md) — Create `:core:common` KMP module and move technical cross-cutting types

  **PR1 (foundations)**

  3. [T01.4](tasks/C01/T01.4-add-event-time.md) — Add `EventTime` (UTC epoch ms + UTC offset seconds)
  4. [T01.5](tasks/C01/T01.5-add-source-id.md) — Add `SourceId` value type with known-source constants
  5. [T01.14](tasks/C01/T01.14-manual-glucose-plausibility.md) — Classify out-of-range manual glucose readings as `OUT_OF_RANGE`
  6. [T01.11](tasks/C01/T01.11-add-display-unit-locale-and-domain-error.md) — Add `DisplayUnit` and `DomainError` KMP foundations
  7. [T01.12](tasks/C01/T01.12-add-clock-and-id-generator-ports.md) — Add pure `Clock` and `IdGenerator` port interfaces in `:core:common`

  **PR1.5 (error logging foundation — separate PR)**

  8. [T01.15](tasks/C01/T01.15-write-adr-0008-error-logging-foundation.md) — Write ADR 0008 (error logging foundation) and apply journal D92/D93
  9. [T01.16](tasks/C01/T01.16-logger-port-and-log-record.md) — Add `Logger` port, `LogRecord`, `TraceId`, `LogEventCode`, and `Severity` in `:core:common`

  **PR2 (Android skeleton)**

  10. [T11.6](tasks/C11/T11.6-app-store-agents-rules.md) — Add component rules in `app-store/AGENTS.md`
  11. [T11.7](tasks/C11/T11.7-app-store-skeleton.md) — Create `:app-store` Android application skeleton
  12. [T02.18](tasks/C02/T02.18-apk-build-in-check-and-ci.md) — Add `:app-store` debug APK build step to `scripts/check.js` and CI

  **PR3a (diary use-cases)**

  13. [T04.8](tasks/C04/T04.8-diary-scaffold-and-manual-glucose-use-cases.md) — Scaffold `:diary` KMP module with `GlucoseEntryService` and `ObserveGlucoseReadingsUseCase`

  **PR3b (write and storage, JVM only)**

  14. [T03.8](tasks/C03/T03.8-core-data-agents-rules.md) — Add component rules in `core/data/AGENTS.md`
  15. [T03.1](tasks/C03/T03.1-sqldelight-kotlin-compatibility-spike.md) — Verify SQLDelight 2.x compatibility with Kotlin 2.4.21 (spike)
  16. [T03.9](tasks/C03/T03.9-glucose-reading-schema-and-migrations.md) — Create `:core:data` `glucose_reading` v1 schema, SQLDelight migrations, and `verifyMigrations`
  17. [T03.11](tasks/C03/T03.11-glucose-repository-and-minimal-write-path.md) — Implement `GlucoseRepository` and minimal single write path for manual glucose

  **PR3c (Android driver and JVM alignment)**

  18. [T03.13](tasks/C03/T03.13-core-data-android-driver.md) — Add the Android target and SQLite driver factory to `:core:data` and align KMP JVM targets

  **PR4 (UI specs)**

  19. [T10.4](tasks/C10/T10.4-ui-core-agents-rules.md) — Add component rules in `ui-core/AGENTS.md`
  20. [T10.5](tasks/C10/T10.5-spec-ui-core-module.md) — Write `:ui-core` module spec (`docs/specs/0006-ui-core.md`)
  21. [T10.6](tasks/C10/T10.6-screen-spec-manual-glucose.md) — Write screen spec for Manual Glucose Entry & List (`docs/specs/ui/0001-manual-glucose.md`)

  **PR4.5a (shared Android library harness and file logger adapter — directly before PR5 wiring)**

  22. [T06.10](tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md) — Shared `com.android.library` harness and `:platform:logging` adapter (rotating files, retention, repeat aggregation)

  **PR4.5b (crash handler and app wiring, from main after 4.5a merges)**

  23. [T06.10](tasks/C06/T06.10-platform-file-logger-adapter-and-retention.md) — Uncaught-crash handler and `:app-store` wiring

  **PR5a (`:ui-core` foundation — branch `feature/ep01-ui-core`, from main after 4.5b merges)**

  24. [T01.17](tasks/C01/T01.17-expose-glucose-plausible-range.md) — Expose the glucose plausible-range bounds for display
  25. [T10.1](tasks/C10/T10.1-ui-core-theme-localization-and-formatting.md) — Scaffold `:ui-core` with theme, accessibility, localization, and unit formatting

  **PR5b-1 (manual glucose state holder and copy — branch `feature/ep01-manual-glucose-state`, from main after 5a merges)**

  26. [T10.7](tasks/C10/T10.7-screen-manual-glucose-entry-and-list.md) — Manual Glucose state holder, `UiState`/effects, and `en`/`ru` copy (JVM tests)

  **PR5b-2 (manual glucose screen — branch `feature/ep01-manual-glucose-screen`, from main after 5b-1 merges)**

  27. [T10.7](tasks/C10/T10.7-screen-manual-glucose-entry-and-list.md) — Manual Glucose Compose screen and `manualGlucoseViewModelFactory`

  **PR5c (wiring — branch `feature/ep01-wiring`, from main after 5b-2 merges), then phone acceptance**

  28. [T11.8](tasks/C11/T11.8-wire-ep01-manual-glucose-slice.md) — Wire EP01 manual glucose vertical slice in `:app-store`

---

## EP02a — App Shell & Diary

- **Status:** done (accepted on the owner's phone 2026-12-15, [D146](journal.md))
- **Goal:** Build `:app-full` as the owner's daily app from this epic on ([D121](journal.md)) and turn both apps into the app of the approved [UI prototype v7](specs/ui/prototype/README.md): Home (reading header with the latest manual glucose until EP03, stat tiles with the 24-hour insulin total, basal reminder, the three latest records), bottom navigation, the ＋ composer sheet with the Insulin and Glucose forms (the EP01 glucose form moves into it), manual insulin with optional site and side and the duplicate prompt, 7-day History with search, edit, time shifts, air-shot toggle, delete and undo, Level A settings, and the basal reminder per scheduled dose; the `:ui-core` theme takes the design-system tokens ([D118](journal.md)).
- **Components touched:** `C01`, `C03`, `C04`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-full` on the phone (and check that `:app-store` builds and opens); Home opens with the header, tiles, and basal reminder; log a bolus with site and side through ＋ and confirm the duplicate prompt on a second identical bolus; log a manual glucose reading and see it in the header; log the basal from the reminder and see the reminder disappear; find, edit (time shift, side, air shot), delete, and undo records in History; restart and confirm everything persists.
- **Planning notes:** breakdown approved by the owner on 2026-12-14 ([D125](journal.md)). EP02a phase rules: the composer shows Insulin · Glucose and opens on Insulin until EP02b adds the meal form; the last-meal tile is absent until EP02b; History and search cover manual glucose and insulin; the basal reminder is an in-app card with no snooze (a notification is later); the unit switches live in Settings and the language follows the system per-app setting (T11.11 closed). UI tasks follow prototype v7 and name their files by responsibility ([D124](journal.md)). PRs are planned at about 500 lines ([D107](journal.md)); PR1 changes the check, so the owner merges it.
- **Tasks (delivery order):**

  **PR1 (`:app-full` skeleton — owner merges)**

  1. [T11.27](tasks/C11/T11.27-app-full-skeleton.md) — Create the `:app-full` application skeleton as the owner's daily app
  2. [T10.22](tasks/C10/T10.22-ui-full-module-skeleton.md) — Create the empty `full`-only `:ui-full` Android module

  **PR2 (theme)**

  3. [T10.23](tasks/C10/T10.23-design-tokens-in-ui-core-theme.md) — Apply the design-system tokens in the `:ui-core` theme

  **Docs A (screen specs: shell, glucose form, insulin form)**

  4. [T10.24](tasks/C10/T10.24-screen-spec-home-and-app-shell.md) — Write screen spec for Home and the app shell (`docs/specs/ui/0013-home-and-app-shell.md`)
  5. [T10.25](tasks/C10/T10.25-revise-ui-spec-0001-into-composer-glucose-form.md) — Revise UI spec 0001 into the composer Glucose form
  6. [T10.8](tasks/C10/T10.8-screen-spec-manual-insulin-logging.md) — Write screen spec for Manual Insulin Logging (`docs/specs/ui/0002-manual-insulin-logging.md`)

  **PR3 (composer)**

  7. [T10.26](tasks/C10/T10.26-composer-sheet-with-glucose-form.md) — Build the composer sheet and move the glucose form into it

  **PR3.5 (Compose UI tests — needs owner approval of the test dependencies)**

  8. [T10.28](tasks/C10/T10.28-compose-ui-tests-in-ui-core.md) — Add Compose UI tests to `:ui-core`

  **PR4 (Home and navigation)**

  9. [T11.28](tasks/C11/T11.28-home-and-navigation-shell-in-both-apps.md) — Add Home and the bottom-navigation shell to both apps

  **PR5 (insulin domain types)**

  10. [T01.9](tasks/C01/T01.9-add-injection-site.md) — Add extensible `InjectionSite` and optional `InjectionSide` value types
  11. [T01.10](tasks/C01/T01.10-add-insulin-units.md) — Add `InsulinUnits` value type

  **PR6 (insulin catalog)**

  12. [T04.18](tasks/C04/T04.18-insulin-catalog-storage-and-defaults.md) — Store the insulin catalog with built-in defaults

  **PR7 (insulin write path)**

  13. [T04.9](tasks/C04/T04.9-log-manual-insulin-with-site.md) — Add the manual insulin write path with site, side, and the duplicate check

  **PR8 (insulin form)**

  14. [T10.27](tasks/C10/T10.27-composer-insulin-form.md) — Add the Insulin form to the composer

  **PR9 (Home tiles)**

  15. [T04.17](tasks/C04/T04.17-home-read-model-and-stat-tiles.md) — Add the Home read model and stat tiles

  **Docs B (screen specs: History, Settings and basal reminder)**

  16. [T10.10](tasks/C10/T10.10-screen-spec-history-and-edit.md) — Write screen spec for 7-Day History, Search & Record Edit (`docs/specs/ui/0004-history-and-edit.md`)
  17. [T10.11](tasks/C10/T10.11-screen-spec-settings-and-basal-reminder.md) — Write screen spec for Level A Settings & Pinned Basal Reminder (`docs/specs/ui/0005-settings-and-basal-reminder.md`)

  **PR10–PR15 (History, edit, delete, search, Settings, basal reminder — one task each)**

  18. [T04.11](tasks/C04/T04.11-history-list-7-day-pagination.md) — Implement 7-day paginated history list end-to-end
  19. [T04.14](tasks/C04/T04.14-record-edit-time-shifts-and-air-shot-toggle.md) — Edit glucose and insulin records with ±10/±30 min shifts, site and side, and the air-shot toggle
  20. [T04.19](tasks/C04/T04.19-delete-restore-and-undo.md) — Delete records with confirmation, restore, and undo
  21. [T04.13](tasks/C04/T04.13-level-a-history-search.md) — Implement Level A history search end-to-end
  22. [T04.12](tasks/C04/T04.12-level-a-settings-and-insulin-catalog.md) — Implement Level A settings, insulin catalog, and custom/default injection sites end-to-end
  23. [T04.16](tasks/C04/T04.16-pinned-basal-reminder-end-to-end.md) — Implement pinned basal reminder end-to-end

---

## EP03 — Real Data & Chart

- **Status:** done (accepted on the owner's phone 2026-12-18, [D170](journal.md))
- **Goal:** Connect the first real source of glucose, insulin, and meals via `:ingest:local-events` (the read-only loopback local companion events API on the same phone; [local-events-api-v1.md](specs/local-events-api-v1.md), [ADR 0005](adr/0005-local-companion-loopback-ingestion.md)) through one sync use case, render the Compose `Canvas` glucose chart (6-hour default view over 3 loaded days, minimap, zoom, jump to date) with event markers (`LO`/`HI` shown, `IMPLAUSIBLE` hidden) and the reading header's stale and no-data states, show imported records in History, and add the Level B basics to the `full` daily build.
- **Components touched:** `C01`, `C03`, `C04`, `C06`, `C07`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-full` on the owner's phone alongside the local companion app; it syncs on opening and by Refresh, and real glucose, insulin, and meal history appears on the chart and (insulin and meals) in History; zoom, the minimap, and jump to date work; the header shows the source, age, and the stale state; a deleted imported dose does not come back after Refresh ([D135](journal.md)); switching units and language updates the chart; `full` shows the range colours, app-computed trend, and TIR tile. `:app-store` builds and shows the same Level A data without them.
- **Planning notes:** breakdown approved by the owner on 2026-12-15 ([D139](journal.md)); decisions [D135](journal.md)–[D139](journal.md). Sync on app open and Refresh is temporary: the product needs continuous background updates, which EP05 plans (T11.29, [D137](journal.md)). DI stays manual (T02.19 done). The meal domain type and `meal` tables arrive here for imported meals; manual meals, meal editing, meal search, and the last-meal tile stay in EP02b ([D125](journal.md)). Before T03.4 and T06.8 the lead checks the companion's real format on the phone; fixtures stay synthetic. Streams: A (ingestion, owns all EP03 migrations), B (chart), and Level B last, after its specs are approved. PRs are sized at about 500 lines of code and docs (D107, D133). Risk tiers (agent-loop skill): R1 for the chart, sync UI and History rows (Sonnet stream lead), R2 for storage, ingestion and sync (Opus stream lead, mutation probes), R3 for the specs and Level B (Opus plus the owner).
- **Tasks (delivery order):**

  **Specs (owner approval)**

  1. [T10.12](tasks/C10/T10.12-screen-spec-glucose-chart.md) — Write screen spec for the glucose chart, the reading header and data sources (`docs/specs/ui/0006-glucose-chart.md`)

  **Stream A — ingestion and sync**

  2. [T01.18](tasks/C01/T01.18-meal-record-domain-type.md) — Add the stored meal record domain type for imported and manual meals
  3. [T01.7](tasks/C01/T01.7-core-port-interfaces.md) — Define the `PullSource` port and per-entity source events
  4. [T03.4](tasks/C03/T03.4-single-write-path-and-plausibility-filtering.md) — Import glucose on the single write path with revisions, deletions and the user-deletion marker
  5. [T03.14](tasks/C03/T03.14-insulin-and-meal-import-storage.md) — Import insulin and meals on the single write path; add the `meal` tables
  6. [T06.8](tasks/C06/T06.8-ingest-local-events-adapter.md) — Create `:ingest:local-events`: read and map one page of the local companion events API
  7. [T06.11](tasks/C06/T06.11-local-events-source-pinning-and-gone.md) — Pin the companion installation and handle `410 Gone`
  8. [T04.20](tasks/C04/T04.20-sync-source-use-case.md) — Sync a pull source through one use case (router, cursor, single flight, status)
  9. [T11.9](tasks/C11/T11.9-app-store-di-and-background-scheduling.md) — Wire the companion source and sync on app open in both apps
  10. [T11.24](tasks/C11/T11.24-app-store-wire-local-events-source.md) — Sync UI in both apps: status, Refresh, new-installation confirmation
  11. [T04.21](tasks/C04/T04.21-imported-records-in-history-and-home.md) — Show imported insulin and meals in History and on Home

  **Stream B — chart**

  12. [T10.2](tasks/C10/T10.2-ui-core-glucose-chart-canvas.md) — Draw the Level A glucose chart: line, axes, ranges and readout
  13. [T10.29](tasks/C10/T10.29-chart-navigation-minimap-and-jump-to-date.md) — Chart navigation: pan, pinch-to-zoom, minimap, Now, jump to date, fullscreen
  14. [T10.30](tasks/C10/T10.30-chart-event-markers-and-reading-header.md) — Chart event markers and the reading header's CGM source states
  15. [T11.10](tasks/C11/T11.10-app-store-wire-3-day-chart.md) — Put the chart on Home in both apps and wire Show on chart

  **Level B basics in `full` (last; specs before code)**

  16. [T07.4](tasks/C07/T07.4-spec-insights-module.md) — Write `:insights` module spec (`docs/specs/0007-insights.md`)
  17. [T10.31](tasks/C10/T10.31-screen-spec-level-b-basics.md) — Write screen spec for the Level B basics in `full`
  18. [T07.5](tasks/C07/T07.5-insights-scaffold-target-range-and-tir.md) — Scaffold `:insights` with the target range and 24-hour TIR
  19. [T07.2](tasks/C07/T07.2-insights-delta-and-trend.md) — Implement app-computed 5-minute glucose delta and trend in `:insights`
  20. [T10.32](tasks/C10/T10.32-ui-full-level-b-basics.md) — Show the Level B basics in `:ui-full` and wire them in `:app-full`

  **Phone-check follow-ups ([D158](journal.md))**

  21. [T10.33](tasks/C10/T10.33-home-one-screen-layout.md) — Fit Home on one screen: tiles in one row, chips in one row
  22. [T10.34](tasks/C10/T10.34-minimap-drag-and-marks.md) — Minimap: drag the frame, meal and insulin marks, day lines, range colours in `full`
  23. [T04.27](tasks/C04/T04.27-last-24h-bolus-only.md) — Count only bolus doses in the Last 24 h tile
  24. [T10.35](tasks/C10/T10.35-compact-reading-header.md) — Compact one-line reading header with an info popup ([D159](journal.md))
  25. [T10.36](tasks/C10/T10.36-home-layout-header-card.md) — Home layout D: centred header card, tile cards, slim basal row ([D164](journal.md))
  26. [T10.37](tasks/C10/T10.37-chart-toolbar-and-minimap-day-lines.md) — Chart toolbar without span chips on Home, Now resets to 6 h, minimap day lines ([D164](journal.md))
  27. [T04.29](tasks/C04/T04.29-basal-reminder-any-source.md) — Basal reminder closes on a basal dose from any source ([D168](journal.md))
  28. [T10.38](tasks/C10/T10.38-chart-default-y-max-250.md) — Chart default Y maximum 250 mg/dL ([D168](journal.md))

  **Settled in planning:** [T02.19](tasks/C02/T02.19-decide-di-and-background-scheduling.md) (done: manual DI, background mechanism at EP05). **Moved to EP05:** [T03.5](tasks/C03/T03.5-reactive-db-change-stream.md).

---

## EP02b — Manual Meals

- **Status:** done (accepted on the owner's phone 2026-12-19, [D188](journal.md); later fixes go to Meals Follow-ups)
- **Goal:** Manual and composite meal logging in the composer as in prototype v7: components with an open unit list, per-unit or per-100 g macros, unit size where the food source gives grams, texture, dish mark, and macro source; whole-meal portion factor and duration under "Meal details"; suggestions from past meals, past components, and the food library; favourite components and meals; Repeat meal (keeps the factor, never the photo); deterministic `kcal` ([D119](journal.md)).
- **Components touched:** `C01`, `C03`, `C04`, `C05`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-full` on the phone; log a multi-component meal using a suggestion and a library item, add a component in a user unit ("handful"), switch one component to per-100 g, set a portion factor and duration, and check `kcal`; pin glucose tablets and log them with ＋, the favourite, and Save; edit a meal from History, delete it and Undo; repeat a manual and an imported meal from History; delete an imported meal and confirm it stays deleted after Refresh; find a meal by Russian text in History search; check the last-meal tile; restart and confirm everything persists. Meal form phone steps (T04.35–T04.42, [D184](journal.md), D185, [D186](journal.md)): (1) the empty form shows the search field and the Repeat list only, with no total card, Meal details or Save; (2) typing shows only the inline results with "New food" and "Save without parsing", and a title-only save shows "Carbs not set" in History; (3) opening that meal shows its title in the field, and Save after a time change works; (4) a title-only row in Repeat fills the field with its title, and the meal cannot be pinned as a favourite; (5) add a component: the pinned total card, the Added rows with ✕, "Add more", "Usually together with …" (or Repeat), Meal details and Save appear; (6) in the component sheet, a Companion meal with reported carbs is found by search and added as one portion; (7) a beer component with blank grams: typing 5, 50, 500 leaves the macros unchanged, and with known grams a change rescales them once; (8) no small / medium / large chips anywhere.
- **Planning notes:** breakdown approved by the owner on 2026-12-17 ([D152](journal.md), [D153](journal.md)). The audit against main after EP03 found the closed `NaturalUnit` enum (spec 3.2 wants an open list), the portion factor outside the meal totals, no meal edit or delete path, and a library of six sourced foods; T01.19 and the module specs fix them first. UI follows prototype v9 (size chips only where the library gives grams; a whole-meal favourite in the editor) through UI spec 0003. Imported meals open read-only with Delete, Repeat, and Show on chart; editing them is later. Photo, barcode, and the LLM component estimate stay in EP04; a larger food library, favourites management in Settings, and the launcher shortcut are later. Streams ([D134](journal.md), [D145](journal.md)): A (data, R2, Opus; run by the epic lead) owns migrations `11.sqm`–`13.sqm`, `:core:domain` meal types, `:core:data`, and every `:diary` port and fake; B (meal UI, R1, Sonnet stream lead) owns the composer meal files, History and Home meal rows, and the `meal_*` string blocks, and starts after T04.10 part 1. The last-meal tile goes after EP03's Home changes. PRs about 500 lines (D107, D133).
- **Tasks (delivery order):**
  1. [T01.6](tasks/C01/T01.6-composite-meal-and-portion-scaling.md) — Add `NaturalUnit`, `MealComponent`, physical invariants, and portion-scaling math (done)
  2. [T05.9](tasks/C05/T05.9-refactor-meal-ai-onto-core-domain-meal-types.md) — Refactor `:meal-ai` onto `:core:domain` meal types (done)
  3. [T10.9](tasks/C10/T10.9-screen-spec-manual-meal-logging.md) — Write screen spec for Manual & Composite Meal Logging (`docs/specs/ui/0003-manual-meal-logging.md`) and prototype v9
  4. [T01.19](tasks/C01/T01.19-meal-domain-for-the-manual-meal-form.md) — Extend the meal domain for the manual meal form (stream A)
  5. [T04.10](tasks/C04/T04.10-log-manual-composite-meal.md) — Log manual and composite meal with deterministic `kcal` end-to-end, in three PRs: part 1 write path, edit, delete and restore (A); part 2 the Meal tab and form core (B); part 3 per-100 g, unit size, texture, and meal details (B)
  6. [T03.12](tasks/C03/T03.12-food-defaults-library.md) — Food defaults library (A)
  7. [T03.15](tasks/C03/T03.15-favourites-storage.md) — Store favourite components and meals (A)
  8. [T04.22](tasks/C04/T04.22-meal-suggestions.md) — Meal suggestions from past meals, past components, and the library: part 1 use case and reads (A), part 2 form autocomplete and component search (B)
  9. [T04.25](tasks/C04/T04.25-history-meal-text-search.md) — Search meal text and components in History (A, with T04.22 part 1)
  10. [T03.16](tasks/C03/T03.16-query-plans-and-bounded-existence-reads.md) — Query-plan test and bounded existence reads (A; EP03 retro, [D157](journal.md))
  11. [T04.24](tasks/C04/T04.24-history-meal-rows-and-editor.md) — Manual meal rows in History, the meal editor, and imported meals read-only with Delete (B)
  12. [T04.15](tasks/C04/T04.15-repeat-meal-end-to-end.md) — Implement Repeat Meal end-to-end (B)
  13. [T04.23](tasks/C04/T04.23-favourites-in-the-meal-form.md) — Favourites in the meal form (B)
  14. [T04.26](tasks/C04/T04.26-home-last-meal-tile.md) — Last-meal tile on Home (B, after EP03's Home changes)
  15. [T04.28](tasks/C04/T04.28-meal-form-layout-to-prototype.md) — Meal form layout to the prototype (A, before acceptance)
  16. [T04.30](tasks/C04/T04.30-composer-keyboard-space.md) — Composer keeps room for the form when the keyboard is open (A)
  17. [T04.31](tasks/C04/T04.31-meal-form-redesign.md) — Meal form redesign (A, two PRs)
  18. [T04.35](tasks/C04/T04.35-meal-form-polish.md) — Meal form polish after phone review (A)
  19. [T04.36](tasks/C04/T04.36-meal-smart-field.md) — One smart meal field: search and describe in one screen (A)
  20. [T04.37](tasks/C04/T04.37-meal-inline-search-and-smart-chips.md) — Meal form: inline search and smart chips (A)
  21. [T04.39](tasks/C04/T04.39-meal-suggestion-list.md) — One smart "Repeat" suggestion list instead of chips and Recent (A)
  22. [T04.38](tasks/C04/T04.38-meal-summary.md) — Meal form summary state and "Save without parsing" (A)
  23. [T04.40](tasks/C04/T04.40-meal-together.md) — "Usually together with …" suggestions in the summary state (A)
  24. [T04.41](tasks/C04/T04.41-title-only-meals.md) — Title-only meals in Repeat, favourites and the editor (A, R2, [D186](journal.md))
  25. [T04.42](tasks/C04/T04.42-remove-size-chips.md) — Remove the size chips (A, R1, [D186](journal.md))

---


## EP04 — Meal AI

- **Status:** in progress *(every task is merged; the phone acceptance result is not recorded yet)*
- **Goal:** The EP02b meal form estimates a meal from its text, a photo, or a nutrition label with the user's own LLM key: camera and barcode buttons on the EP02b form (V1), "Parse with AI" as the first inline result (V1′), the AI draft as the V2 summary state with the photo and ✦, refinement in place with Undo, components with an "AI", "label" or "barcode" mark, estimates shown with "~", and Save as "Checked, save". Human-in-the-loop (never auto-saved), no dose advice, `kcal` recomputed deterministically, only the current meal sent to the provider the user consented to, and the key only in Android Keystore ([spec 7](spec.md#7-llm-integration-meal-analysis-from-photos-and-text-descriptions-level-a), [UI spec 0003 section 9](specs/ui/0003-manual-meal-logging.md#9-ai-draft-ep04)).
- **Components touched:** `C01`, `C03`, `C04`, `C05`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; in Settings → AI choose a provider, enter a model and your own key, and check that the key is never shown again; type "a small portion of pea soup with croutons" and tap "Parse with AI": the consent dialog names the provider and its host, then the draft card and AI components with "~" appear and nothing is saved; refine "half the portion" in the same field and see version 2; take a meal photo and estimate photo plus text; scan a barcode into a "barcode" component, and read a nutrition table photo into a "label" component; parse a single food ("syrniki") into one AI component; edit a component, check that `kcal` follows the formula, and tap "Checked, save"; the meal shows in History with its photo; close the form mid-estimate and reopen the last AI draft without a new request; switch on airplane mode and see the manual-entry fallback; withdraw consent and remove the key in Settings; repeat the same check on `:app-full`.
- **Planning notes (re-plan 2026-12-18 on main `dc750272`; breakdown approved by the owner on 2026-12-18, [D177](journal.md)):** the audit found `:llm`, `:llm:openai-compat`, `:meal-ai` (`MealVisionAnalyzer`, guardrails, read-only tools) and `:tools:meal-ai-cli` done (T05.5, T05.10, T05.11), the Android Ktor engine already in both apps (EP03), `meal.photo_file_ref` and `MacroSource.LLM`/`BARCODE` in storage, and these gaps: no `SecureSecretStore` port in `:core:common` (only `ApiKey`), no `:platform:keystore`, no request cache, no photo files, no AI settings or consent, no `is_dish` or `portion` in the LLM schema, and no UI. The AI part extends the EP02b meal form (D171 layout, T04.31) instead of a Meal Composer screen: T10.13 and T05.4 are won't fix, their content moves to UI spec 0003 section 9, UI spec 0005 section 9, T03.17, T04.32 and T04.33. The owner then brought barcode scanning back and added the component search estimate and a fuller LLM threat pass ([D172](journal.md)): the Label button opens a sheet with "Scan barcode" (Google code scanner, a new dependency group approved by the owner, [D175](journal.md); Open Food Facts through a new `:food:openfoodfacts` module, [D176](journal.md)) and "Photo of the nutrition table" (read by the LLM); a decision-model pre-check is measured in the dev CLI only ([D173](journal.md), [research 0005](research/0005-decision-models-meal-pre-check.md)). T05.6 (narrower dosing guardrail) waits for live-run evidence from this epic; T05.7 (daily token budget) stays later, the per-request `max_tokens` and call budget bound the cost. Every task is R2 or R3: Opus reviews every PR, and each R3 PR also passes the owner's gate before merge. Streams ([D134](journal.md), [D145](journal.md)): A (the epic lead, Opus) owns the migration `15.sqm`, `:core:common`, `:platform:keystore`, `:core:data`, `:diary` ports and fakes, `:meal-ai`, `:food:openfoodfacts`, and the dev CLI; B (an Opus stream lead) owns the AI files in `:ui-core` (the AI row, the draft card, the AI settings screen), the `ai_*` string block, and the apps' AI wiring files, and starts after T05.12 and EP02b T04.37 and T04.38 merge, with the owner re-checking the canvas first ([D175](journal.md)) (T04.31 is merged); the T04.32/T04.33 changes to the EP02b meal form files are made only by stream B. Developers: Sonnet for M and L, Haiku for S fix rounds (D163). PRs about 500 lines (D107, D133).
- **Tasks (delivery order):**
  1. [T05.5](tasks/C05/T05.5-llm-meal-analysis-adapter.md) — Implement BYO-key OpenAI-compatible LLM meal analysis adapter, guardrails, tools, streaming, and dev CLI (done)
  2. [T05.10](tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) — Extract generic `:llm` module and rename `:meal-ai:openai-compat` to `:llm:openai-compat` (done)
  3. [T06.2](tasks/C06/T06.2-platform-keystore-adapter.md) — `SecureSecretStore` port and the `:platform:keystore` Android adapter (A, R3, M)
  4. [T03.17](tasks/C03/T03.17-ai-request-cache-and-ai-settings-storage.md) — Store AI requests and AI settings, `15.sqm` (A, R2, M; parallel with T06.2 in the second clone)
  5. [T05.12](tasks/C05/T05.12-meal-analysis-for-the-meal-form.md) — Meal analysis for the meal form: dish flag, units, refinement, label (A, R3, M)
  6. [T05.13](tasks/C05/T05.13-meal-ai-threat-hardening.md) — Meal AI threat hardening and red-team set (A, R3, M)
  7. [T03.18](tasks/C03/T03.18-meal-photo-files.md) — Keep meal photos as private files (A, R2, M; parallel with T05.13)
  8. [T05.3](tasks/C05/T05.3-open-food-facts-ktor-adapter.md) — `BarcodeFoodLookup` port and the Open Food Facts adapter module (A, R2, M)
  - [T03.19](tasks/C03/T03.19-several-photos-per-meal.md) — Up to 3 photos per meal (A, R2, M; owner, D187; before T04.33)
  - [T05.15](tasks/C05/T05.15-several-photos-in-one-ai-request.md) — Up to 3 photos in one AI request (A, R3, S; after T03.19, before T04.33)
  9. [T05.14](tasks/C05/T05.14-decision-pre-check-experiment.md) — Decision-model pre-check experiment in the dev CLI (A, R1, M; measurement only, any time after T05.12)
  10. [T10.39](tasks/C10/T10.39-ai-settings-and-consent.md) — AI settings: provider, own key, and consent (B, R3, M)
  11. [T04.32](tasks/C04/T04.32-ai-draft-in-the-meal-form.md) — AI draft in the meal form: parse and refine (B, R3, L)
  12. [T04.33](tasks/C04/T04.33-meal-photo-and-label.md) — Meal photos in the meal form (B, R3, M)
  13. [T04.34](tasks/C04/T04.34-barcode-scan-in-the-meal-form.md) — Barcode scan in the meal form (B, R2, M; after the scanner dependency is approved)
  14. [T04.43](tasks/C04/T04.43-ai-error-messages-and-logging.md) — AI error messages and failure logging (B, R1, S; from the phone run, D214)
  15. [T11.26](tasks/C11/T11.26-manual-log-export.md) — Error log screen and manual log export (B, R2, M; before the phone acceptance, D215)
  16. [T04.45](tasks/C04/T04.45-meal-form-acceptance-polish.md) — Refine Send button, refine in the editor, editor chip rows (B, R1, M; from the phone acceptance)

---

## EP05 — Full Edition (Level B Analytics & Alerts)

- **Status:** in progress *(runs in parallel with the model epics, epic branch `epic/ep05`, [D385](journal.md))*
- **Goal:** Add `full`-only Level B capabilities to `:app-full` (which exists from EP02a) in `:insights`: glycemic analytics (TIR/TBR/TAR/GMI and 24-hour AGP), app-computed 5-minute delta/trend, threshold alerts, and the "no glucose data" staleness alert (localized in `:app-full`), while `:app-store` remains strictly Level A.
- **Components touched:** `C07`, `C10`, `C11`
- **Acceptance scenario:** the edition check passes (`:app-store` has no Level B dependency and no Analytics tab); install `:app-full` on the phone over the owner's stored glucose data, open Analytics from the bottom bar, switch 7, 14, 30 and 90 days and see the five range bands with grey consensus goals, mean, GMI (from 10 days of data), CV, sensor coverage and days with data, and the 24-hour AGP; switch the unit to mmol/L and see the values follow; change the target range in Settings and see the bands follow; a period with under 70 % coverage shows the "not enough data" card. Alerts and their notifications are the Forecast epic's ([D190](journal.md)); delta, trend and target lines were accepted in EP03.
- **Planning notes (audit of prototype v6):** Analytics needs its own approved prototype version before T10.14 is ready (DoR 7); `full` UI lives in `:ui-full` and each app owns its shell ([ADR 0004](adr/0004-shared-level-a-ui-and-localization.md) amendment, D121); T11.12 keeps only the Level B wiring. Level B basics for the daily build (target range, range colours, app-computed trend, TIR tile) move into EP03; the Level F model comes after EP03, once real CGM data exists. The `:insights` spec (T07.4), scaffold (T07.5), and delta and trend (T07.2) are delivered in EP03; EP05 extends T07.4's spec for its own tasks. Continuous background sync at the CGM cadence, alerts, and a current widget need the background mechanism decided at EP05 planning ([D137](journal.md)). **Re-planned 2026-12-19 ([D190](journal.md)):** T11.29 and T03.5 move to Widget & Watch Server and T07.3 to Forecast, What-if & Predictive Alerts; EP05 keeps the analytics. Planning audit: T11.12 is only the Level B wiring now (the `:app-full` scaffold is T11.27); period analytics over 90 days need a slim one-shot range read, not the full-row reactive flow (the `(timestamp_utc_ms, id)` index serves the scan).
- **Tasks (delivery order):**
  1. [T04.75](tasks/C04/T04.75-diary-period-sample-read.md) — One-shot period sample read (R2, S; [D366](journal.md))
  2. [T07.1](tasks/C07/T07.1-insights-tir-gmi-and-agp.md) — Period analytics and AGP in `:insights` (R3, M), with [T07.10](tasks/C07/T07.10-tir-tile-carry-forward.md) — 24-hour tile carry-forward (R3, S)
  3. [T10.14](tasks/C10/T10.14-screen-spec-level-b-analytics-and-alerts.md) — Analytics prototype version and UI spec 0008, analytics only (R3, M; in parallel with 1–2)
  4. [T10.80](tasks/C10/T10.80-ui-full-analytics-screen.md) — Analytics screen in `:ui-full` (R3, M)
  5. [T11.12](tasks/C11/T11.12-app-full-scaffold-and-level-b-wiring.md) — Level B analytics wiring in `:app-full` (R3, S)

---

## Later Epics (Coarse — Detailed Tasks Cut Just in Time)

These vertical epics stay coarse (scope bullets only) until upstream research ([docs/research/](research/)), spec open questions ([docs/spec.md Section 10](spec.md#10-open-questions-for-the-next-iteration)), dependency approvals (`D48`), and evidence audits are settled, and detailed task lists are cut just in time when an epic becomes next (`D84`).

### Later: Direct CGM (Libre 2)

- **Status:** in progress *(Level F, `full` only; plan approved by the owner, [D202](journal.md))*
- **Goal:** `full` reads the owner's EU Libre 2 itself (NFC scan, BLE minute stream, decryption by the external OOP2 app, no keys in `ddiary`), keeps every minute's factory value in `:data-f`, and writes one reading per 5 minutes to Level A as source `cgm_direct`, labelled "factory" until the Glucometer Calibration epic ([ADR 0011](adr/0011-direct-libre2-reading-with-oop2.md), [research 0006](research/0006-libre2-direct-reading-feasibility.md)).
- **Components touched:** `C08`, `C10`, `C11`
- **Acceptance scenario (trial, [D203](journal.md)):** in the daytime with a meter at hand, install `:app-full`, check that `:app-store` has no Level F module or Bluetooth permission, scan the running sensor, confirm the takeover, see the warm-up or streaming state and a new Level A reading every 5 minutes on Home with the "factory" label, turn Bluetooth off for 15 minutes and back on, rescan to fill the gap, release the sensor and give it back to the companion by a companion scan. The final switch from the companion comes after Glucometer Calibration.
- **Planning notes:** every PR is R3 and waits for the owner's "Merge it". Developers work only from [spec 0008](specs/0008-cgm-direct.md) (clean rewrite, ADR 0011 Section 1). The BLE job runs in the single `full` foreground service ([ADR 0009](adr/0009-background-service-and-tick.md)), and NFC tags go through the app shell's reader-mode switch from the NFC pen plan; T11.34 and T11.23 wait for both. The libre2 lead owns the `:data-f` migrations.
- **Tasks (delivery order):**
  1. [T11.19](tasks/C11/T11.19-spec-direct-cgm.md) — ADR 0011, spec 2.1, module specs, threat model (with [T10.18](tasks/C10/T10.18-screen-spec-direct-cgm-sensor.md), UI spec 0010, and the research tasks T11.13–T11.18)
  2. [T08.2](tasks/C08/T08.2-data-f-level-f-storage.md) — `:data-f` sessions and minute readings
  3. [T11.20](tasks/C11/T11.20-cgm-direct-nfc-scan-and-activation.md) — `:cgm-direct` scaffold and parsing
  4. [T11.22](tasks/C11/T11.22-cgm-direct-sensor-lifecycle.md) — sensor lifecycle
  5. [T11.21](tasks/C11/T11.21-cgm-direct-ble-streaming.md) — BLE session state machine and packet assembly
  6. [T11.33](tasks/C11/T11.33-cgm-direct-nfc-reader-and-oop2-bridge.md) — NFC reader and OOP2 bridge
  7. [T08.7](tasks/C08/T08.7-calibration-scaffold-and-direct-cgm-pipeline.md) — `:calibration` pipeline with the identity lens
  8. [T10.42](tasks/C10/T10.42-direct-cgm-sensor-screen.md) — sensor screen, Data sources row, header source label
  9. [T11.34](tasks/C11/T11.34-cgm-direct-gatt-adapter-and-stream-job.md) — GATT adapter and the stream job
  10. [T11.23](tasks/C11/T11.23-cgm-direct-raw-storage-and-wiring.md) — `:app-full` wiring

### Later: Glucometer Calibration

- **Status:** in progress *(Level F, `full` only; every task is merged, phone acceptance open, [D212](journal.md))*
- **Goal:** a fingerstick corrects the Libre 2 values of the current sensor for a while, visibly and reversibly; the factory value stays the default scale and a new sensor starts clean.
- **Components touched:** `C08`, `C10`
- **Acceptance scenario:** with ddiary holding a Libre 2 that reads clearly high, log a fingerstick on a flat trend: within 15 minutes the chart lowers the last 2 hours and the following values, the header says "Libre 2 · calibrated", and the sensor screen shows the fingerstick as used; exclude it and the values return; a fingerstick during a fast change is listed as not used; a new sensor shows no correction.
- **Planning notes:** [research 0008](research/0008-libre2-meter-calibration-backtest.md) (no method beat factory on average, persistent fits were worse); the owner keeps a correction because factory and LibreLink at times read clearly high ([D210](journal.md)); method and numbers in the [`:calibration` module spec](specs/0010-calibration.md) ([D211](journal.md)); UI in [UI spec 0011](specs/ui/0011-meter-calibration.md); the fingerstick form is unchanged. Re-run the backtest on ddiary's own pair log after about 3 months before changing a constant.
- **Tasks (in order):**
  1. [T08.8](tasks/C08/T08.8-data-f-calibration-check-table.md) `calibration_check` table (R3, S), after T08.2.
  2. [T08.3](tasks/C08/T08.3-calibration-meter-offset-engine.md) meter offset lens (R3, M), after T08.7.
  3. [T08.9](tasks/C08/T08.9-calibration-coordinator-wiring.md) coordinator and re-import (R3, M).
  4. [T10.43](tasks/C10/T10.43-sensor-screen-meter-calibration.md) card, list and Settings switch (R3, M), after T10.42.

### Later: Widget & Watch Server

- **Status:** in progress *(Level A, `store` + `full`; Level B additions in `full`)*
- **Goal:** keep data current with the app closed through one background service per app, show the latest reading in an ongoing notification and a home-screen widget; the watch server follows once `ddiary` is the primary source.
- **Components touched:** `C10`, `C11` (`C07` for the `full` additions)
- **Acceptance scenario:** Install `:app-full` next to the local companion; with Background updates on, lock the phone overnight: in the morning the chart has every companion reading, each arrived within about a minute of the companion's grid; the notification shows the latest value on the lock screen and hides it when the switch is off; the widget shows the value, age, source arrow and the last 4 hours, goes stale after 15 minutes without data, and opens Home on tap; after a reboot the service runs without opening the app; turning Background updates off removes the notification. `full` adds the range band, range colour and app-computed delta. `:app-store` builds and shows the Level A parts.
- **Planning notes:** plan approved by the owner on 2026-12-19 ([D194](journal.md)–[D197](journal.md)): mechanism [ADR 0009](adr/0009-background-service-and-tick.md) (Proposed; accepted after T11.29's overnight phone check), UI in [UI spec 0015](specs/ui/0015-background-widget-and-notification.md), threat model updated. The Libre 2 BLE work later joins the same service as a long-lived job with `connectedDevice` (Direct CGM). The typed change stream T03.5 is not needed and moves to Forecast, What-if & Predictive Alerts. Streams: background (T11.30 → T11.29 → T10.40) and widget (T11.2 in parallel with T11.30), then T11.31. Shared files: this epic owns the foreground-service block in both app manifests, `:platform:background` and `:platform:widget`; strings in the `background_` and `widget_` blocks. Risk tiers: R2 for the service and sync, R1 for the widget and Settings, R3 for the Level B additions (owner gate).
- **Tasks (delivery order):**

  1. [T02.44](tasks/C02/T02.44-manifest-rules-background-and-widget.md) — Manifest rules for the background service and the widget (R3, S; the owner merges)
  2. [T11.30](tasks/C11/T11.30-platform-background-service-and-tick.md) — Create `:platform:background`: foreground service, sync tick, boot start, notification (R2, M)
  3. [T11.2](tasks/C11/T11.2-platform-widget-glance.md) — Implement the `:platform:widget` Glance widget, Level A (R1, M)
  4. [T11.29](tasks/C11/T11.29-continuous-background-sync.md) — Keep data current in the background in both apps; overnight phone check (R2, M)
  5. [T10.40](tasks/C10/T10.40-settings-background-updates.md) — Settings → Background updates and the Home setup card (R1, M)
  6. [T11.31](tasks/C11/T11.31-level-b-widget-and-notification.md) — Level B in `full`: range band, colour and app-computed delta (R3, S)
  7. [T11.3](tasks/C11/T11.3-platform-watch-server.md) — `:platform:watch-server` loopback server, off by default, `/info.json` Level A (R3, M; [D218](journal.md))
  8. [T11.35](tasks/C11/T11.35-watch-server-level-b.md) — Level B fields of the watch feed in `full` (R3, S)
  9. [T11.37](tasks/C11/T11.37-widget-resize-keeps-all-elements.md) — Widget keeps all elements when resized, chart grows with height (R1, S; [D250](journal.md))
  10. [T11.38](tasks/C11/T11.38-widget-and-notification-tap-opens-once.md) — A widget or notification tap opens the app once (R1, XS; [D250](journal.md))
  11. [T11.36](tasks/C11/T11.36-watch-server-level-f.md) — Level F and the last bolus and meal in the watch feed (R3, M; [D251](journal.md))
  12. [T11.39](tasks/C11/T11.39-widget-forecast-and-iob-line.md) — Forecast and insulin on board in the widget (R3, M; [D251](journal.md))

### Later: NFC Smart Pen

- **Status:** in progress *(Level A, `store` + `full`)*
- **Goal:** Holding a NovoPen 6 / Echo Plus to the phone while ddiary is open logs what the pen dispensed: the insulin is asked once per pen, likely air shots are marked and switchable, doses already in the diary are skipped, and a result sheet offers Undo. A dose log only, never dose advice.
- **Components touched:** `C01`, `C03`, `C04`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; open ddiary and hold a pen to the phone: the New pen sheet shows the model and dose count; choose its insulin and "last 7 days", Save: the result lists the new doses with a 2 U flow check marked as an air shot; switch one air shot off and on; History and the chart show the doses with the default site; hold the pen again: "No new doses"; delete one pen dose in History and read again: it stays deleted; doses the companion already imported show as already in the diary; a basal pen closes the basal reminder; Settings → NFC pens shows the pen, Forget keeps the doses and the next read asks for the insulin again.
- **Planning notes (2026-12-19 on main `6c4f0c16`; breakdown approved by the owner on 2026-12-19, [D199](journal.md), [D200](journal.md)):** research [0007](research/0007-novopen-nfc-protocol-and-licensing.md); clean implementation and tap reader in [ADR 0010](adr/0010-nfc-smart-pen-reading.md) (Proposed); [UI spec 0009](specs/ui/0009-nfc-pen-scan-flow.md) and prototype v12; this epic owns the Level A migrations of the period (`17.sqm`). Streams: A = T06.12 → T06.6 (protocol); B = T03.20 → T04.3 + T04.2 (one PR) → T10.16 → T10.41; T11.32 joins them. T06.6 needs the `PenScan` types from T04.2. NFC dispatch with the Libre reader follows ADR 0010 Decision 3.
- **Tasks (delivery order):**
  1. [T06.7](tasks/C06/T06.7-research-novopen-nfc-protocol.md) — Research NovoPen 6 / Echo Plus NFC protocol and store-policy feasibility (done)
  2. [T10.15](tasks/C10/T10.15-screen-spec-nfc-pen-scan-flow.md) — Screen spec for the NFC pen scan flow (done)
  3. [T03.20](tasks/C03/T03.20-nfc-pen-registry-storage.md) — Store remembered NFC pens and the air-shot window, `17.sqm` (A, R2, M; stream B)
  4. [T06.12](tasks/C06/T06.12-nfc-pen-module-and-framing.md) — `:platform:nfc-pen` module and Type 4 / PHD / 11073 codecs (A, R2, M; stream A, parallel with 3)
  5. [T04.3](tasks/C04/T04.3-air-shot-detection-and-override.md) — Air-shot rule and window setting (A, R2, S; one PR with 6)
  6. [T04.2](tasks/C04/T04.2-nfc-pen-import-and-default-site.md) — Import an NFC pen scan through `InsulinEntryService` (A, R2, M)
  7. [T06.6](tasks/C06/T06.6-platform-nfc-pen-adapter.md) — NFC pen session, `IsoDep` transport and `PenTagReader` (A, R2, M; after 4 and 6)
  8. [T10.16](tasks/C10/T10.16-screen-nfc-pen-scan-flow.md) — NFC pen sheet in `:ui-core` (A, R1, M; after 6)
  9. [T10.41](tasks/C10/T10.41-settings-nfc-pens.md) — Settings → NFC pens and the air-shot window (A, R1, M; after 3 and 5)
  10. [T11.32](tasks/C11/T11.32-app-nfc-reader-mode-wiring.md) — NFC reader-mode switch and pen wiring in both apps, NFC in the manifest check (A, R3, S; after T02.44; last; the owner merges)
  11. [T04.44](tasks/C04/T04.44-pen-already-in-diary-rows.md) — "already in the diary" rows on the pen result sheet (A, R2, S; after 6; deferred from T10.16)
  - [T06.22](tasks/C06/T06.22-pen-read-order-measurement.md) — measure the order and the time of a pen read, the ground for a faster read (A, R1, S; phone feedback).
  - [T06.23](tasks/C06/T06.23-pen-read-early-stop.md) — stop a pen read at the first known dose (A, R2, M; after T06.22; phone feedback).
  - [T10.87](tasks/C10/T10.87-pen-result-popup.md) — the result of a pen read as a pop-up card that says the doses are saved and closes by itself (A, R1, M; [D450](journal.md), phone feedback).
  - [T10.92](tasks/C10/T10.92-pen-card-switch.md) — the pen card: a "Dose | Air shot" switch on each dose and Done instead of the delete button (A, R1, S; [D455](journal.md)).

### Later: Physiological Model

- **Status:** in progress *(Level F, `full` only; research first, epic branch `epic/model`, [D385](journal.md), [D386](journal.md))*
- **Components touched:** `C04`, `C08`, `C10`
- **Scope:**
  - Audit `docs/spec.md` Section 6 (and related sections) for domain-claim evidence levels (`research` / `observation` / `hypothesis`).
  - Implement `:model` default insulin action curves, IOB/COB, default ISF and $K_{\text{carb}}$ with manual priority; then the experimental personal insulin curve and ISF from correction episodes ([research 0009](research/0009-personal-insulin-action-timing.md), [research 0010](research/0010-isf-carb-factor-iob-cob.md)).
  - Define Level A history/timeline extension point for Level F events.
  - Implement `:model` 30-minute unexplained-rise detector.
- **Tasks (delivery order):**
  1. [T08.20](tasks/C08/T08.20-model-module-scaffold.md) — `:model` scaffold with the `ModelVersion` tag (R3, S)
  2. [T08.21](tasks/C08/T08.21-model-insulin-action-curve-and-iob.md) — insulin action curve and IOB (R3, M)
  3. [T08.22](tasks/C08/T08.22-model-default-isf-carb-factor-and-manual-priority.md) — default ISF and $K_{\text{carb}}$, manual priority (R3, M)
  4. [T08.23](tasks/C08/T08.23-model-carbs-on-board.md) — carbs on board (R3, S); after 2–4 `epic/model` merges into main for the Forecast epic ([D297](journal.md))
  5. [T08.24](tasks/C08/T08.24-data-f-model-profile.md) — `:data-f` model profile and manual timings, migration 3 (R2, M)
  6. [T08.25](tasks/C08/T08.25-model-snapshot-service.md) — `:model` snapshot service (R3, M)
  7. [T10.60](tasks/C10/T10.60-screen-spec-model-parameters.md) — UI spec 0019, model parameters screen (R3, S)
  8. [T10.61](tasks/C10/T10.61-model-parameters-screen.md) — model parameters screen: body weight, manual ISF, $K_{\text{carb}}$ and timings (R2, M)
  9. [T08.27](tasks/C08/T08.27-model-snapshot-meal-inputs.md) — snapshot meal inputs for the forecast (R2, S); append-only, the forecast switches to it ([D315](journal.md))
  10. [T10.62](tasks/C10/T10.62-home-iob-cob-tiles.md) — Home tile row: last bolus only (defect fix), carbs in 24 h, IOB and COB inside the Insulin and Food tiles (R3, M, two PRs); part 1 (Level A defect fix) before T08.28, part 2 after the forecast's speed classes reach main ([D318](journal.md), [D319](journal.md))
     - [T10.63](tasks/C10/T10.63-home-tile-last-line-clip.md) — Home tile last line squeezed and clipped at font scale 1.3 (R1, S); a defect from T10.62 part 1, before T08.28
     - [T08.29](tasks/C08/T08.29-meal-absorption-texture-sugars.md) — the model's meal absorption policy: texture, sugars share and a smooth fat-protein shift (R3, L, two PRs), then T10.62 part 2b, then T08.28 ([D397](journal.md), [D400](journal.md), [D401](journal.md)); [T08.30](tasks/C08/T08.30-food-library-sugars-share.md) fills the library's sugars share; then the target model in the re-planned order ([D437](journal.md)–[D439](journal.md)):
       1. [T05.21](tasks/C05/T05.21-meal-ai-sugars-in-meal-mode.md), sugars per component from the meal AI in MEAL mode, and [T08.30](tasks/C08/T08.30-food-library-sugars-share.md), the library's sugars share and texture, so the sugars-share ramp has real inputs;
       2. ([T08.34](tasks/C08/T08.34-meal-timing-backtest-deconvolved.md), the backtest, is dropped by the owner until he asks for it; the coefficients stay priors);
       3. [T08.32](tasks/C08/T08.32-gastric-emptying-queue-model.md), the gastric emptying queue as version 3, a pure function in `:model`;
       4. [T08.36](tasks/C08/T08.36-meal-absorption-v3-wiring.md), the snapshot, forecast and app wiring, then the phone APK;
       5. [T08.33](tasks/C08/T08.33-remove-meal-absorption-v2.md), removal of version 2;
       6. in parallel: [T08.35](tasks/C08/T08.35-personal-emptying-coefficients.md), the personal emptying coefficients, and [T10.64](tasks/C10/T10.64-home-cob-line.md), the Home COB line (T10.62 part 2b on version 3);
       7. [T04.60](tasks/C04/T04.60-meal-sugars-show-edit-barcode.md): sugars shown and edited per component, and read from the barcode (owner request 2026-12-21);
       8. done: [T05.20](tasks/C05/T05.20-meal-ai-texture-and-label-sugars.md), automatic texture capture
  11. [T08.28](tasks/C08/T08.28-model-personal-carb-factor.md) — experimental personal $K_{\text{carb}}$ from the user's meals, backtested before use (R3, M); the forecast's most valuable next input ([D311](journal.md), [D313](journal.md))
  12. [T08.5](tasks/C08/T08.5-model-personal-insulin-timings.md) — experimental personal insulin curve fitted from the user's history, backtested before use (R3, sliced later)
  13. [T08.4](tasks/C08/T08.4-model-kcarb-isf-and-iob-cob.md) — experimental personal ISF fitted from the user's correction episodes, backtested before use (R3, sliced later)
  14. [T08.26](tasks/C08/T08.26-model-daily-balance-isf-and-drift.md) — experimental daily-balance ISF and its drift over time (R3, sliced later)
  15. [T08.6](tasks/C08/T08.6-model-unexplained-rise-detector.md) — unexplained-rise detector (after T03.5 reaches main)
  16. [T08.1](tasks/C08/T08.1-audit-spec-section-6-evidence-levels.md) — evidence-level audit of the rest of spec Section 6

### Later: Forecast, What-if & Predictive Alerts

- **Status:** in progress *(Level F, `full` only; alerts and meal-absorption research first, the engine after the model, epic branch `epic/forecast`, [D385](journal.md))*
- **Components touched:** `C09`, `C10`, `C11`
- **Scope:**
  - Define versioned `GlucoseForecastEngine` contract and backtesting harness.
  - Implement baseline 3–4 h physiological forecast engine with inertia and 20–30 min predictive hypoglycemia alert evaluator.
  - Notifications foundation (channels, permission, localized texts) with the Level B threshold and "no glucose data" alerts: [T07.3](tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md) (evaluation), [T11.50](tasks/C11/T11.50-app-full-glucose-alert-notifications.md) (notifications), [T07.20](tasks/C07/T07.20-alert-settings-storage.md) (settings storage), [T07.21](tasks/C07/T07.21-alert-silence-and-vibration-only.md) (silence, vibration only), [T11.51](tasks/C11/T11.51-alert-lock-screen-and-vibration-only.md) (lock screen, vibration-only channels), [T07.22](tasks/C07/T07.22-alerts-as-diapilot.md) and [T11.52](tasks/C11/T11.52-alert-escalation-and-lock-screen.md) (alerts as in diapilot, D330) and [T10.65](tasks/C10/T10.65-glucose-alert-settings-screen.md) (settings screen, [UI spec 0017](specs/ui/0017-glucose-alert-settings.md)) ([D190](journal.md), [D323](journal.md)).
  - Typed DB change stream for the alert and model consumers: [T03.5](tasks/C03/T03.5-reactive-db-change-stream.md) ([D197](journal.md)).
  - [T11.36](tasks/C11/T11.36-watch-server-level-f.md) — Level F fields of the watch feed in `full`: insulin on board, forecast line, the watch hint (never a dose; [D219](journal.md)).
  - Implement non-dosing What-if simulation controller (slider at `0`, band only, never copies into diary).
  - Specify and implement Forecast & What-if Simulator Overlay UI and `:app-full` live-loop wiring.
  - [T10.85](tasks/C10/T10.85-dextrose-row.md) — one-tap logging of dextrose tablets during a low (R3, M; [D447](journal.md)).
  - [T10.83](tasks/C10/T10.83-forecast-four-hours-and-smooth-what-if.md) — the forecast line of 4 hours and a smooth What-if slider (R3, S; [D445](journal.md)).
  - [T09.18](tasks/C09/T09.18-forecast-inertia-keeps-the-trend.md) — the forecast keeps the movement of the trend, no return to the start value (R3, S; [D444](journal.md)).
  - [T09.19](tasks/C09/T09.19-forecast-starts-at-the-current-value.md) — the forecast starts at the newest reading, only its rate is smoothed (R3, S; [D453](journal.md)).
  - Design and tasks of the forecast ([ADR 0014](adr/0014-forecast-engine-contract-and-band.md), [spec 0012](specs/0012-forecast.md), [UI spec 0016](specs/ui/0016-forecast-overlay-and-what-if.md)): [T09.10](tasks/C09/T09.10-forecast-module-scaffold.md), [T09.11](tasks/C09/T09.11-meal-speed-class-policy.md), [T09.12](tasks/C09/T09.12-forecast-backtest-and-band-table.md), [T09.13](tasks/C09/T09.13-forecast-provider-wiring.md), [T10.66](tasks/C10/T10.66-forecast-overlay-prototype.md), [T10.67](tasks/C10/T10.67-forecast-overlay-ui.md), [T10.68](tasks/C10/T10.68-what-if-strip.md).

### Later: Additional Level A Sources & Activity

- **Status:** open *(coarse; Level A, `store` + `full`)*
- **Split ([D385](journal.md)):** the activity bullets below now belong to [Later: Activity](#later-activity); Nightscout, xDrip and Health Connect glucose stay here for later.
- **Components touched:** `C03`, `C06`, `C10`
- **Scope:**
  - Implement additional Level A glucose adapters (`:ingest:nightscout`, `:ingest:xdrip`, `:ingest:healthconnect` glucose).
  - Implement cross-source glucose deduplication on the single write path.
  - Add `activity_sample` SQLDelight migration, `ActivityRepository`, and `:ingest:healthconnect` physical activity adapter.
  - Add physical activity line overlay to the 3-day glucose chart.

### Later: Activity

- **Status:** in progress *(Level A, `store` + `full`; research 0013 first, epic branch `epic/activity`, [D385](journal.md))*
- **Components touched:** `C03`, `C06`, `C10`
- **Scope** ([research 0013](research/0013-physical-activity-metric-and-insulin-sensitivity.md), [UI spec 0018](specs/ui/0018-activity-band-and-manual-activity.md), [D354](journal.md)):
  - [T01.40](tasks/C01/T01.40-activity-domain-types.md) activity domain types and [T04.70](tasks/C04/T04.70-activity-ports-entry-service-and-router.md) ports, entry service and router route (one PR).
  - [T03.10](tasks/C03/T03.10-activity-sample-schema-and-repository.md) `activity_sample` and `activity_session` (`18.sqm`) and the repository.
  - [T06.20](tasks/C06/T06.20-ingest-healthconnect-module-scaffold.md) `:ingest:healthconnect` scaffold (owner), then [T06.4](tasks/C06/T06.4-ingest-healthconnect-activity.md) the Health Connect activity adapter.
  - [T10.17](tasks/C10/T10.17-chart-physical-activity-overlay.md) the chart activity band and [T10.75](tasks/C10/T10.75-composer-activity-tab.md) the composer Activity tab.
  - [T11.60](tasks/C11/T11.60-healthconnect-app-wiring-and-permissions.md) app wiring and Health Connect permissions (owner).
  - [T11.61](tasks/C11/T11.61-health-connect-data-sources-row.md) Health Connect row in Settings → Data sources.
  - [T10.77](tasks/C10/T10.77-activity-delete-with-undo.md) delete with undo and [T10.78](tasks/C10/T10.78-activity-sessions-in-history.md) sessions in History, split from T10.75 ([D357](journal.md)).
  - [T10.79](tasks/C10/T10.79-home-chart-plot-height-budget.md) Home plot height budget with the band and y-label spacing ([D358](journal.md)).
  - [T04.76](tasks/C04/T04.76-history-air-shots-activity-and-time-chips.md) History without air shots, a session on the chart, time chips forward; [T11.63](tasks/C11/T11.63-widget-tap-single-instance.md) one copy of the app from the widget (phone feedback).
  - [T10.82](tasks/C10/T10.82-chart-navigation-and-meal-tap.md) chart: double-tap zoom, hour lines, day label, meal tap (phone feedback).
  - [T10.84](tasks/C10/T10.84-settings-start-screen.md) Settings as a short start screen of groups ([D446](journal.md), phone feedback).
  - [T10.86](tasks/C10/T10.86-meal-search-and-details.md) Meal form: a search that stays in sight, the name in the form, details in a window ([D449](journal.md), phone feedback).
  - [T10.89](tasks/C10/T10.89-meal-form-compact.md) — compact meal form with protein and fat, and suggestions that match looser names (A, R1, L; [D451](journal.md), phone feedback).
  - [T10.90](tasks/C10/T10.90-meal-editor-same-as-new.md) — the meal editor as the same form as a new meal, and "Refine with AI" in both (A, R1, M; after T10.89, [D452](journal.md)).
  - [T10.91](tasks/C10/T10.91-portion-factor-into-counts.md) — a picked or repeated meal carries its factor in the amounts, not as a hidden ×2 (A, R2, S; [D454](journal.md)).
  - [T10.88](tasks/C10/T10.88-whole-grams.md) — carbohydrates in whole grams on Home, in History and on the chart (A, R1, S; phone feedback).
  - [T10.81](tasks/C10/T10.81-steps-strip-under-heart-rate.md) the steps strip under the heart rate line, after the sleep strip ([D443](journal.md)).
  - **Phone acceptance items (owner's phone, real data):** the Home card with the activity band present (and later with the sleep strip on the fullscreen chart), in light and dark theme, glucose plot readable and axis labels apart; the expired Health Connect changes token falls back to a fresh backfill ([T11.60](tasks/C11/T11.60-healthconnect-app-wiring-and-permissions.md)). Until then the merged Home card ([T10.17](tasks/C10/T10.17-chart-physical-activity-overlay.md)) counts as unverified.
  - Sleep ([D356](journal.md), after T10.17): [T01.41](tasks/C01/T01.41-sleep-domain-types.md) and [T04.71](tasks/C04/T04.71-sleep-ports-entry-service-and-router.md) domain types, ports and router route (one PR), [T03.36](tasks/C03/T03.36-sleep-session-schema-and-repository.md) schema and repository, [T06.21](tasks/C06/T06.21-ingest-healthconnect-sleep.md) the Health Connect sleep adapter, [T10.76](tasks/C10/T10.76-chart-sleep-strip.md) the chart sleep strip, [T11.62](tasks/C11/T11.62-healthconnect-sleep-wiring-and-permission.md) wiring and `READ_SLEEP`.

### Later: diapilot History Import

- **Status:** open *(coarse; Level A, `store` + `full`)*
- **Components touched:** `C03`, `C06`
- **Scope:**
  - Near the end, when the owner switches from diapilot to ddiary, the owner provides a diapilot database dump with about 5 months of data ([D122](journal.md)); the local companion API already serves history from its floor date in EP03, so the dump adds the older part.
  - Map the diapilot schema to ours (glucose, insulin, meals; provenance and external IDs), import once through the single write path, and deduplicate against data already synced from the local companion.
  - The dump stays on the owner's machine and phone and never enters the repository or any LLM request; tests use a synthetic sample.
  - First look (2026-12-19, lead, read-only): food notes keep components as text lines "name = carbs · grams" in their analysis (about half of the notes), barcode notes add protein, fat and kcal, and library presets keep components as JSON. Components carry carbs and grams only, so the spec must decide unknown protein and fat; match to Companion meals by external ID or time is still to check.
  - The imported history feeds the Level F model research and backtesting.

### Later: Meals Follow-ups

- **Status:** open *(coarse; Level A, `store` + `full`; after EP02b, [D155](journal.md))*
- **Components touched:** `C03`, `C04`, `C10`, `C11`
- **Scope:**
  - Grow the embedded food library beyond the six EP02b foods; every value keeps a cited source (T03.12 rule). Candidate input: the 42 diapilot meal presets with components, matched to sourced values (see "Later: diapilot History Import"); the presets themselves never enter the repository.
  - Favourites in Settings → Food: list, unpin, and manual reorder (EP02b orders newest pin first).
  - Edit an imported meal (EP02b opens it read-only with Delete, Repeat, and Show on chart); decide how an edit coexists with later source revisions ([D135](journal.md)).
  - Launcher shortcut to favourites ([spec 3.6](spec.md#36-composer--level-a), [D119](journal.md)).
  - Structured components from the local companion API, if [D154](journal.md) is decided.
  - Anchor semantics after typing grams from blank: anchor once typing settles? (owner decides first; audit B3).
  - Per-100 g basis usable with blank grams (a new owner decision first; audit P14).
  - Together hygiene: cancel the job on close and reopen, debounce name changes, exclude or label carb-less titles (audit B8, B9).
  - Search rule consolidation: drop the UI carbs filter, add a `searchMeals` query-plan test (audit B10; title-only meals are searchable, T04.41).
  - Discard dialog does not notice a retyped title in the editor of a title-only meal (T04.41 review).
  - Test renames and dead code: `ComposerMealSmartChipsUiTest`, `MealFormQuickChipsTest`, `stopTogether`.
  - Component-amount model refactor: one pure model for basis, grams, anchor, and exact values with property-style tests.
  - Shared record-failure logger: rename `logManualGlucoseFailure` for meals.
  - Offset tests: relative time and usual-time across a change of the user's UTC offset.
  - Process: re-tier a task that touches a `:core:domain` invariant to R2 with a consumer trace; batch phone-found decisions into one spec PR before the code PRs.
  - On-device multilingual semantic search over meals and foods, hybrid with the lexical search, after an offline recall experiment ([D162](journal.md), [research 0004](research/0004-semantic-meal-search.md)).

---

## Pending Decisions
Undecided ideas and unapplied owner decisions live as `[idea]` and `[decided]` entries in [docs/journal.md](journal.md) (`grep "\[idea\]\|\[decided\]" docs/journal.md`).
