# Feature Epics & Delivery Order (`ddiary`)

Single source of truth for vertical feature delivery order and epic-to-task membership. Functional requirements live in [docs/spec.md](spec.md), architectural components (`C01`–`C11`) and module boundaries live in [docs/architecture.md](architecture.md#24-components-and-module-mapping), decisions in [docs/adr/](adr/), security boundaries in [docs/security/threat-model.md](security/threat-model.md), and individual task definitions and status in [docs/tasks/](tasks/).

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

- **Status:** open
- **Goal:** Build and install `:app-store` on the owner's phone with one end-to-end vertical slice: manually enter a glucose value and see it in the list, passing through every layer (`:core:domain` → glucose table in `:core:data` → `:diary` use-case → `:ui-core` screen → `:app-store`). Includes the Gradle edition fitness check (`T02.2`) and an APK build step in `node scripts/check.js` and CI.
- **Components touched:** `C01`, `C02`, `C03`, `C04`, `C10`, `C11`
- **Acceptance scenario:** Build `:app-store` APK via `node scripts/check.js` / Gradle, install on the owner's phone (`adb install` or copying the APK), launch the app, enter a manual glucose value, verify it appears in the list, restart the app, and confirm the reading persists from local SQLite.
- **Tasks (delivery order):**
  1. [T02.2](tasks/C02/T02.2-gradle-edition-boundary-fitness-check.md) — Add Gradle edition-boundary fitness check
  2. [T01.4](tasks/C01/T01.4-add-event-time.md) — Add `EventTime` (UTC epoch ms + UTC offset seconds)
  3. [T01.5](tasks/C01/T01.5-add-source-id.md) — Add `SourceId` value type with known-source constants
  4. [T01.13](tasks/C01/T01.13-extract-core-common-module.md) — Create `:core:common` KMP module and move technical cross-cutting types
  5. [T01.11](tasks/C01/T01.11-add-display-unit-locale-and-domain-error.md) — Add `DisplayUnit` and `DomainError` KMP foundations
  6. [T01.12](tasks/C01/T01.12-add-clock-and-id-generator-ports.md) — Add pure `Clock` and `IdGenerator` port interfaces in `:core:common`
  6. [T03.8](tasks/C03/T03.8-core-data-agents-rules.md) — Add component rules in `core/data/AGENTS.md`
  7. [T03.1](tasks/C03/T03.1-sqldelight-kotlin-compatibility-spike.md) — Verify SQLDelight 2.x compatibility with Kotlin 2.3.0 (spike)
  8. [T03.9](tasks/C03/T03.9-glucose-reading-schema-and-migrations.md) — Create `:core:data` `glucose_reading` v1 schema, SQLDelight migrations, and `verifyMigrations`
  9. [T03.11](tasks/C03/T03.11-glucose-repository-and-minimal-write-path.md) — Implement `GlucoseRepository` and minimal single write path for manual glucose
  10. [T04.8](tasks/C04/T04.8-diary-scaffold-and-manual-glucose-use-cases.md) — Scaffold `:diary` KMP module with `LogGlucoseUseCase` and `ObserveGlucoseReadingsUseCase`
  11. [T10.4](tasks/C10/T10.4-ui-core-agents-rules.md) — Add component rules in `ui-core/AGENTS.md`
  12. [T10.5](tasks/C10/T10.5-spec-ui-core-module.md) — Write `:ui-core` module spec (`docs/specs/0006-ui-core.md`)
  13. [T10.1](tasks/C10/T10.1-ui-core-theme-localization-and-formatting.md) — Scaffold `:ui-core` with theme, accessibility, localization, and unit formatting
  14. [T10.6](tasks/C10/T10.6-screen-spec-manual-glucose.md) — Write screen spec for Manual Glucose Entry & List (`docs/specs/ui/0001-manual-glucose.md`)
  15. [T10.7](tasks/C10/T10.7-screen-manual-glucose-entry-and-list.md) — Implement Manual Glucose Entry & List screen in `:ui-core`
  16. [T11.6](tasks/C11/T11.6-app-store-agents-rules.md) — Add component rules in `app-store/AGENTS.md`
  17. [T11.7](tasks/C11/T11.7-app-store-skeleton.md) — Create `:app-store` Android application skeleton
  18. [T02.18](tasks/C02/T02.18-apk-build-in-check-and-ci.md) — Add `:app-store` debug APK build step to `scripts/check.js` and CI
  19. [T11.8](tasks/C11/T11.8-wire-ep01-manual-glucose-slice.md) — Wire EP01 manual glucose vertical slice in `:app-store`

---

## EP02 — Manual Diary

- **Status:** open
- **Goal:** Complete manual Level A diary workflows on `:app-store`: manual insulin logging (with optional `InjectionSite` and insulin catalog), manual/composite meal logging with deterministic `kcal`, 7-day paginated history and search, record editing (including quick time shifts, repeat meal, site edit/clear, and manual air-shot toggle), Level A settings, and pinned basal reminder.
- **Components touched:** `C01`, `C03`, `C04`, `C05`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; log a bolus dose with an injection site, a basal dose, and a multi-component meal; verify all entries appear in the 7-day history list, search finds the meal, editing a meal component recalculates `kcal` deterministically, editing/clearing the injection site and toggling air-shot persists across restart, Repeat Meal creates a fresh entry, and the pinned basal reminder reflects logged basal doses.
- **Tasks (delivery order):**
  1. [T01.9](tasks/C01/T01.9-add-injection-site.md) — Add extensible `InjectionSite` value type
  2. [T01.10](tasks/C01/T01.10-add-insulin-units.md) — Add `InsulinUnits` value type
  3. [T01.6](tasks/C01/T01.6-composite-meal-and-portion-scaling.md) — Add `NaturalUnit`, `MealComponent`, physical invariants, and portion-scaling math
  4. [T05.9](tasks/C05/T05.9-refactor-meal-ai-onto-core-domain-meal-types.md) — Refactor `:meal-ai` onto `:core:domain` meal types
  5. [T03.12](tasks/C03/T03.12-food-defaults-library.md) — Food defaults library (`FoodDefaultsSource` port in `:core:domain` + local `:core:data` store)
  6. [T10.8](tasks/C10/T10.8-screen-spec-manual-insulin-logging.md) — Write screen spec for Manual Insulin Logging (`docs/specs/ui/0002-manual-insulin-logging.md`)
  7. [T04.9](tasks/C04/T04.9-log-manual-insulin-with-site.md) — Log manual insulin dose with optional `InjectionSite` end-to-end
  8. [T10.9](tasks/C10/T10.9-screen-spec-manual-meal-logging.md) — Write screen spec for Manual & Composite Meal Logging (`docs/specs/ui/0003-manual-meal-logging.md`)
  9. [T04.10](tasks/C04/T04.10-log-manual-composite-meal.md) — Log manual and composite meal with deterministic `kcal` end-to-end
  10. [T10.10](tasks/C10/T10.10-screen-spec-history-and-edit.md) — Write screen spec for 7-Day History, Search & Record Edit (`docs/specs/ui/0004-history-and-edit.md`)
  11. [T04.11](tasks/C04/T04.11-history-list-7-day-pagination.md) — Implement 7-day paginated history list end-to-end
  12. [T04.13](tasks/C04/T04.13-level-a-history-search.md) — Implement Level A history search end-to-end
  13. [T04.14](tasks/C04/T04.14-record-edit-time-shifts-and-air-shot-toggle.md) — Implement record edit with ±10/±30 min time shifts, site edit/clear, and air-shot toggle end-to-end
  14. [T04.15](tasks/C04/T04.15-repeat-meal-end-to-end.md) — Implement Repeat Meal end-to-end
  15. [T10.11](tasks/C10/T10.11-screen-spec-settings-and-basal-reminder.md) — Write screen spec for Level A Settings & Pinned Basal Reminder (`docs/specs/ui/0005-settings-and-basal-reminder.md`)
  16. [T04.12](tasks/C04/T04.12-level-a-settings-and-insulin-catalog.md) — Implement Level A settings, insulin catalog, and custom/default injection sites end-to-end
  17. [T04.16](tasks/C04/T04.16-pinned-basal-reminder-end-to-end.md) — Implement pinned basal reminder end-to-end

---

## EP03 — Real Data & 3-Day Chart

- **Status:** open
- **Goal:** Connect the first real source of glucose, insulin, and meals via `:ingest:local-events` (the read-only loopback local companion events API on the same phone; [local-events-api-v1.md](specs/local-events-api-v1.md), [ADR 0005](adr/0005-local-companion-loopback-ingestion.md)), render the 3-day Compose `Canvas` glucose chart with event markers (`LO`/`HI` shown, `IMPLAUSIBLE` hidden), settle DI and background ingestion scheduling (`T02.19`), and enable multilingual localization (`en`/`ru`) and unit formatting (`mg/dL` / `mmol/L`).
- **Components touched:** `C01`, `C02`, `C03`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the owner's phone alongside the local companion app; sync on app resume and manual refresh so real glucose, insulin, and meal history from the local companion app is ingested through `:core:data`'s single write path; verify the owner's phone displays the real history on the 3-day chart and in the history feed, pinch-to-zoom and jump-to-date work, and switching locale (`en`/`ru`) and units (`mg/dL` ↔ `mmol/L`) updates the UI cleanly.
- **Tasks (delivery order):**
  1. [T01.7](tasks/C01/T01.7-core-port-interfaces.md) — Define core port interfaces (`PullSource`, `PushSource`, `SecureSecretStore`)
  2. [T03.4](tasks/C03/T03.4-single-write-path-and-plausibility-filtering.md) — Implement ingestion batch dedup, revision/deletion handling, plausibility filtering, and sync cursor persistence on single write path
  3. [T03.5](tasks/C03/T03.5-reactive-db-change-stream.md) — Implement reactive `:core:data` DB change stream
  4. [T06.8](tasks/C06/T06.8-ingest-local-events-adapter.md) — Implement `:ingest:local-events` KMP `PullSource` adapter for the local companion events API
  5. [T02.19](tasks/C02/T02.19-decide-di-and-background-scheduling.md) — Settle architecture open questions 7.2 (background scheduling) and 7.3 (DI approach)
  6. [T10.12](tasks/C10/T10.12-screen-spec-glucose-chart.md) — Write screen spec for 3-Day Glucose Chart (`docs/specs/ui/0006-glucose-chart.md`)
  7. [T10.2](tasks/C10/T10.2-ui-core-glucose-chart-canvas.md) — Implement Level A Compose `Canvas` glucose chart with overlay extension slots
  8. [T11.9](tasks/C11/T11.9-app-store-di-and-background-scheduling.md) — Wire DI and background ingestion scheduling in `:app-store`
  9. [T11.24](tasks/C11/T11.24-app-store-wire-local-events-source.md) — Wire `:ingest:local-events` source, loopback-only network config, and source-pinning confirmation in `:app-store`
  10. [T11.10](tasks/C11/T11.10-app-store-wire-3-day-chart.md) — Wire 3-day glucose chart in `:app-store`
  11. [T11.11](tasks/C11/T11.11-app-store-wire-locale-and-unit-switching.md) — Wire live locale (`en`/`ru`) and unit (`mg/dL`/`mmol/L`) switching in `:app-store`

---

## EP04 — Meal AI

- **Status:** open
- **Goal:** Deliver photo/text meal estimation via the BYO-key LLM adapter (`LlmClient` + `MealVisionAnalyzer` with Structured Output guardrails, deterministic `kcal` recomputation, zero glucose/PII transmission, and request cache) plus the editable meal draft composer screen (AI draft, barcode lookup, food defaults, and manual edits).
- **Components touched:** `C03`, `C05`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; store a BYO LLM API key in Android Keystore, submit a meal photo or description, receive an editable draft (never auto-saved, no dosing advice, `kcal` recomputed deterministically), adjust a component or portion scale, save it into the diary, and confirm it appears in history.
- **Tasks (delivery order):**
  1. [T06.2](tasks/C06/T06.2-platform-keystore-adapter.md) — Implement `:platform:keystore` Android `SecureSecretStore` adapter
  2. [T05.5](tasks/C05/T05.5-llm-meal-analysis-adapter.md) — Implement BYO-key OpenAI-compatible LLM meal analysis adapter, guardrails, tools, streaming, and dev CLI
  3. [T05.10](tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) — Extract generic `:llm` module and rename `:meal-ai:openai-compat` to `:llm:openai-compat`
  4. [T05.3](tasks/C05/T05.3-open-food-facts-ktor-adapter.md) — Implement `BarcodeFoodLookup` port, fake, and Open Food Facts Ktor adapter
  5. [T10.13](tasks/C10/T10.13-screen-spec-meal-composer.md) — Write screen spec for Meal Composer (`docs/specs/ui/0007-meal-composer.md`)
  6. [T05.4](tasks/C05/T05.4-meal-draft-composer-controller.md) — Meal Composer vertical slice (storage, draft controller, UI screen, and `:app-store` wiring)

---

## EP05 — Full Edition (Level B Analytics & Alerts)

- **Status:** open
- **Goal:** Ship `:app-full` alongside `:app-store` with `full`-only Level B capabilities in `:insights`: glycemic analytics (TIR/TBR/TAR/GMI and 24-hour AGP), app-computed 5-minute delta/trend, threshold alerts, and the "no glucose data" staleness alert (localized in `:app-full`), while `:app-store` remains strictly Level A.
- **Components touched:** `C07`, `C10`, `C11`
- **Acceptance scenario:** Verify `T02.2` edition fitness check passes (`:app-store` has zero Level B/F dependencies or permissions); install `:app-full` on the phone, inspect TIR/TBR/TAR/GMI and AGP bands over stored glucose data, verify 5-minute delta/trend and chart target lines render, and trigger a threshold and no-data notification.
- **Tasks (delivery order):**
  1. [T07.4](tasks/C07/T07.4-spec-insights-module.md) — Write `:insights` module spec (`docs/specs/0007-insights.md`)
  2. [T07.1](tasks/C07/T07.1-insights-tir-gmi-and-agp.md) — Scaffold `:insights` (Level B) and implement TIR/TBR/TAR/GMI and AGP analytics
  3. [T07.2](tasks/C07/T07.2-insights-delta-and-trend.md) — Implement app-computed 5-minute glucose delta and trend in `:insights`
  4. [T07.3](tasks/C07/T07.3-insights-threshold-and-no-data-alerts.md) — Implement Level B threshold alerts and "no glucose data" alert in `:insights`
  5. [T10.14](tasks/C10/T10.14-screen-spec-level-b-analytics-and-alerts.md) — Write screen spec for Level B Analytics & Alerts (`docs/specs/ui/0008-level-b-analytics-and-alerts.md`)
  6. [T11.12](tasks/C11/T11.12-app-full-scaffold-and-level-b-wiring.md) — Scaffold `:app-full` and wire Level A + Level B analytics & alerts vertical slice

---

## Later Epics (Coarse — Blocked on Research / Open Questions)

These vertical epics are intentionally coarse until their upstream research items ([docs/research/](research/)), spec open questions ([docs/spec.md Section 10](spec.md#10-open-questions-for-the-next-iteration)), dependency approvals (`D48`), and evidence audits (`T08.1`) are settled.

### Later: NFC Smart Pen

- **Status:** open *(coarse; Level A, `store` + `full`)*
- **Components touched:** `C04`, `C06`, `C10`, `C11`
- **Tasks (delivery order):**
  1. [T06.7](tasks/C06/T06.7-research-novopen-nfc-protocol.md) — Research NovoPen 6 / Echo Plus NFC protocol and store-policy feasibility
  2. [T06.6](tasks/C06/T06.6-platform-nfc-pen-adapter.md) — Implement `:platform:nfc-pen` Android NFC smart-pen `PushSource` adapter
  3. [T04.2](tasks/C04/T04.2-nfc-pen-import-and-default-site.md) — Implement NFC smart-pen import use-case with optional default injection site
  4. [T04.3](tasks/C04/T04.3-air-shot-detection-and-override.md) — Implement automatic air-shot detection and manual override
  5. [T10.15](tasks/C10/T10.15-screen-spec-nfc-pen-scan-flow.md) — Write screen spec for NFC Smart-Pen Scan Flow (`docs/specs/ui/0009-nfc-pen-scan-flow.md`)
  6. [T10.16](tasks/C10/T10.16-screen-nfc-pen-scan-flow.md) — Implement NFC Smart-Pen Scan Flow UI (`:ui-core` and `:app-store` wiring)

### Later: Additional Level A Sources & Activity

- **Status:** open *(coarse; Level A, `store` + `full`)*
- **Components touched:** `C03`, `C06`, `C10`
- **Tasks (delivery order):**
  1. [T06.1](tasks/C06/T06.1-ingest-nightscout-adapter.md) — Implement `:ingest:nightscout` KMP `PullSource` adapter
  2. [T06.5](tasks/C06/T06.5-ingest-xdrip-adapter.md) — Implement `:ingest:xdrip` Android broadcast `PushSource` adapter
  3. [T06.3](tasks/C06/T06.3-ingest-healthconnect-glucose.md) — Implement `:ingest:healthconnect` glucose `PullSource` adapter
  4. [T03.6](tasks/C03/T03.6-cross-source-glucose-deduplication.md) — Implement cross-source glucose deduplication
  5. [T03.10](tasks/C03/T03.10-activity-sample-schema-and-repository.md) — Add `activity_sample` SQLDelight migration and `ActivityRepository`
  6. [T06.4](tasks/C06/T06.4-ingest-healthconnect-activity.md) — Implement `:ingest:healthconnect` physical activity `PullSource` adapter
  7. [T10.17](tasks/C10/T10.17-chart-physical-activity-overlay.md) — Add physical activity line overlay to 3-day glucose chart

### Later: Widget & Watch Server

- **Status:** open *(coarse; Level A, `store` + `full`)*
- **Components touched:** `C11`
- **Tasks (delivery order):**
  1. [T11.2](tasks/C11/T11.2-platform-widget-glance.md) — Implement `:platform:widget` Jetpack Glance home-screen widget
  2. [T11.3](tasks/C11/T11.3-platform-watch-server.md) — Implement `:platform:watch-server` loopback `127.0.0.1` HTTP server

### Later: Direct CGM (Libre 2)

- **Status:** open *(coarse; Level F, `full` only — independent of glucometer calibration)*
- **Components touched:** `C08`, `C10`, `C11`
- **Tasks (delivery order):**
  1. [T11.13](tasks/C11/T11.13-research-libre2-nfc-activation-and-readout.md) — Research FreeStyle Libre 2 NFC sensor activation and NFC readout
  2. [T11.14](tasks/C11/T11.14-research-libre2-ble-and-decryption.md) — Research FreeStyle Libre 2 BLE connection and packet decryption
  3. [T11.15](tasks/C11/T11.15-research-libre2-oop2-licensing-and-ip.md) — Research OOP2 decryption helper and its licensing/IP risk
  4. [T11.16](tasks/C11/T11.16-research-libre2-sensor-lifecycle.md) — Research FreeStyle Libre 2 sensor lifecycle (warm-up, expiry, replacement)
  5. [T11.17](tasks/C11/T11.17-research-libre2-official-app-coexistence.md) — Research FreeStyle Libre 2 coexistence with the official Abbott app
  6. [T11.18](tasks/C11/T11.18-research-libre2-regional-variants.md) — Research FreeStyle Libre 2 regional sensor variants
  7. [T11.19](tasks/C11/T11.19-spec-direct-cgm.md) — Write direct CGM spec section and `:cgm-direct` module spec
  8. [T08.2](tasks/C08/T08.2-data-f-level-f-storage.md) — Scaffold `:data-f` isolated Level F SQLDelight database
  9. [T11.20](tasks/C11/T11.20-cgm-direct-nfc-scan-and-activation.md) — Implement `:cgm-direct` Libre 2 NFC scan and sensor activation
  10. [T11.21](tasks/C11/T11.21-cgm-direct-ble-streaming.md) — Implement `:cgm-direct` Libre 2 BLE streaming and packet decoding
  11. [T11.22](tasks/C11/T11.22-cgm-direct-sensor-lifecycle.md) — Implement `:cgm-direct` Libre 2 sensor lifecycle (warm-up, expiry, replacement)
  12. [T10.18](tasks/C10/T10.18-screen-spec-direct-cgm-sensor.md) — Write screen spec for Direct CGM Sensor Setup & Status (`docs/specs/ui/0010-direct-cgm-sensor.md`)
  13. [T11.23](tasks/C11/T11.23-cgm-direct-raw-storage-and-wiring.md) — Persist raw Libre 2 sensor values in `:data-f` and wire `:cgm-direct` into `:app-full`

### Later: Glucometer Calibration

- **Status:** open *(coarse; Level F, `full` only)*
- **Components touched:** `C08`, `C10`, `C11`
- **Tasks (delivery order):**
  1. [T08.3](tasks/C08/T08.3-calibration-wls-engine.md) — Implement `:calibration` WLS glucometer calibration engine
  2. [T10.19](tasks/C10/T10.19-screen-spec-glucometer-calibration.md) — Write screen spec for Glucometer Calibration Flow (`docs/specs/ui/0011-glucometer-calibration.md`)

### Later: Physiological Model

- **Status:** open *(coarse; Level F, `full` only)*
- **Components touched:** `C04`, `C08`
- **Tasks (delivery order):**
  1. [T08.1](tasks/C08/T08.1-audit-spec-section-6-evidence-levels.md) — Audit `docs/spec.md` Section 6 (and related sections) for domain-claim evidence levels
  2. [T08.4](tasks/C08/T08.4-model-kcarb-isf-and-iob-cob.md) — Implement `:model` $K_{\text{carb}}$, rolling per-site ISF, and IOB/COB
  3. [T08.5](tasks/C08/T08.5-model-personal-insulin-timings.md) — Implement `:model` 4-phase personal insulin timing estimation (per-site)
  4. [T04.7](tasks/C04/T04.7-level-f-history-extension-point.md) — Define Level A history/timeline extension point for Level F events
  5. [T08.6](tasks/C08/T08.6-model-unexplained-rise-detector.md) — Implement `:model` 30-minute unexplained-rise detector

### Later: Forecast, What-if & Predictive Alerts

- **Status:** open *(coarse; Level F, `full` only)*
- **Components touched:** `C09`, `C10`, `C11`
- **Tasks (delivery order):**
  1. [T09.1](tasks/C09/T09.1-forecast-engine-contract-and-backtesting.md) — Define versioned `GlucoseForecastEngine` contract and backtesting harness
  2. [T09.2](tasks/C09/T09.2-forecast-baseline-engine-and-inertia.md) — Implement baseline 3–4 h physiological forecast engine with inertia
  3. [T09.3](tasks/C09/T09.3-forecast-what-if-simulator.md) — Implement non-dosing What-if simulation controller
  4. [T09.4](tasks/C09/T09.4-forecast-predictive-hypo-alerts.md) — Implement 20–30 min predictive hypoglycemia alert evaluator
  5. [T10.20](tasks/C10/T10.20-screen-spec-forecast-and-what-if.md) — Write screen spec for Forecast & What-if Simulator Overlay (`docs/specs/ui/0012-forecast-and-what-if.md`)
  6. [T11.5](tasks/C11/T11.5-app-full-composition-root.md) — Wire Level F live loop, What-if overlay, and predictive alerts in `:app-full`

---

## Pending Decisions
Undecided ideas and unapplied owner decisions live as `[idea]` and `[decided]` entries in [docs/journal.md](journal.md) (`grep "\[idea\]\|\[decided\]" docs/journal.md`).
