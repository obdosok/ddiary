# Epics & Delivery Plan (`ddiary`)

Single source of truth for delivery order and milestones. Functional requirements live in [docs/spec.md](spec.md), module boundaries in [docs/architecture.md](architecture.md), decisions in [docs/adr/](adr/), security boundaries in [docs/security/threat-model.md](security/threat-model.md), and individual task definitions and status in [docs/tasks/](tasks/).

Task status lives **only** in each task file under `docs/tasks/<epic>/`, never here. See [docs/tasks/README.md](tasks/README.md) for the Definition of Ready.

---

## E01 — Core Domain Foundations
- **Goal:** Establish `:core:domain` with explicit T1D domain types (including `InjectionSite` and `InsulinUnits`), plausibility hygiene, deterministic macro math, KMP cross-cutting foundations (`DisplayUnit`, `AppLocale`, `DomainError`, pure `Clock`/`IdGenerator` interfaces), and core ports with zero platform dependencies.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:core:domain`
- **Depends on:** none
- **Done when:**
  - All `:core:domain` types and ports compile in `commonMain` with zero Android/external dependencies (except owner-approved coroutines for `PushSource` `Flow`).
  - Fast JVM unit tests cover all boundaries and invalid inputs via `node scripts/check.js`.
  - No raw ambiguous glucose floats, raw dose floats, system clock calls, or non-deterministic calorie math exist in `:core:domain`.
- **Links:** [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [spec 3.1–3.2](spec.md#31-insulin-bolus-basal-and-nfc-smart-pens-level-a), [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [spec 8.3](spec.md#83-multilingual-localization-level-a), [architecture 3.1–3.3](architecture.md#31-core-domain-types-coredomain), [docs/specs/0001-core-domain.md](specs/0001-core-domain.md)

### Tasks
- [T01.1](tasks/E01/T01.1-rename-shared-to-core-domain.md): Rename `:shared` to `:core:domain`.
- [T01.2](tasks/E01/T01.2-glucose-plausibility-classification.md): Implement glucose plausibility classification.
- [T01.3](tasks/E01/T01.3-fix-glucose-value-mmol-rounding.md): Fix `GlucoseValue` `mmol/L` rounding behavior.
- [T01.4](tasks/E01/T01.4-add-event-time.md): Add `EventTime` (UTC epoch ms + UTC offset seconds).
- [T01.5](tasks/E01/T01.5-add-source-id.md): Add `SourceId` value type with known-source constants.
- [T01.6](tasks/E01/T01.6-composite-meal-and-portion-scaling.md): Add composite meal and portion-scaling math.
- [T01.7](tasks/E01/T01.7-core-port-interfaces.md): Define core port interfaces (`PullSource`, `PushSource`, `SecureSecretStore`).
- [T01.8](tasks/E01/T01.8-api-key-value-type.md): Add `ApiKey` secret-masking value type in `:core:domain`.
- [T01.9](tasks/E01/T01.9-add-injection-site.md): Add extensible `InjectionSite` value type (`abdomen`, `arm`, `thigh` constants).
- [T01.10](tasks/E01/T01.10-add-insulin-units.md): Add `InsulinUnits` value type (non-negative finite insulin dose).
- [T01.11](tasks/E01/T01.11-add-display-unit-locale-and-domain-error.md): Add `DisplayUnit`, `AppLocale`, and `DomainError` KMP foundations.
- [T01.12](tasks/E01/T01.12-add-clock-and-id-generator-ports.md): Add pure `Clock` and `IdGenerator` port interfaces.

---

## E02 — Harness v2: Module, Static Analysis & Docs Fitness
- **Goal:** Automate architectural, static-analysis, logging-safety, and documentation invariants in `scripts/check.js` and CI before adding further modules.
- **Level / Edition:** Cross-cutting (enforces A / B / F boundaries; `store` + `full`)
- **Modules:** Build & verification scripts (`build.gradle.kts`, `:arch-test`, `scripts/check.js`, `.github/workflows/check.yml`, `AGENTS.md`)
- **Depends on:** E01
- **Done when:**
  - `node scripts/check.js` runs JVM tests across all Gradle modules, edition fitness checks (`T02.2`, required before E07/E08), Kotlin static analysis, logging ban (`T02.14`), and docs consistency checks.
  - Deliberate violations (Level A → B/F dependency, raw logging in main sources, lint/SAST issue, broken doc link, or invalid ADR status) fail `node scripts/check.js`; an architecture edit without an ADR edit prints a warning.
  - Code comment, Definition of Ready, journal, and domain-claim evidence rules are documented.
- **Links:** [architecture 2.3](architecture.md#23-edition-dependency-rule-and-fitness-check), [ADR 0002](adr/0002-store-and-full-editions.md), [AGENTS.md](../AGENTS.md)

### Tasks
- [T02.1](tasks/E02/T02.1-all-module-jvm-tests-in-check.md): Run all-module JVM tests from `scripts/check.js`.
- [T02.2](tasks/E02/T02.2-gradle-edition-boundary-fitness-check.md): Add Gradle edition-boundary fitness check *(prerequisite for E07/E08)*.
- [T02.3](tasks/E02/T02.3-detekt-static-analysis.md): Add Kotlin static analysis/SAST via `detekt`.
- [T02.4](tasks/E02/T02.4-docs-consistency-check.md): Add docs consistency check wired into `scripts/check.js`.
- [T02.5](tasks/E02/T02.5-code-comment-rule.md): Document the code comment rule in `AGENTS.md`.
- [T02.6](tasks/E02/T02.6-verify-gitleaks-checksum-in-ci.md): Verify the gitleaks download in `.github/workflows/check.yml`.
- [T02.7](tasks/E02/T02.7-pr-size-check.md): Add a PR size check in CI and locally.
- [T02.8](tasks/E02/T02.8-adapt-agent-loop-and-planning-skills.md): Adapt the `agent-loop` and `planning-and-task-breakdown` skills to this repository.
- [T02.9](tasks/E02/T02.9-adapt-pull-request-skill.md): Adapt the `pull-request` skill to the owner-pushes rule.
- [T02.10](tasks/E02/T02.10-konsist-arch-test-and-accept-adrs.md): Add `:arch-test` Konsist architectural boundary tests and accept ADRs 0001–0003.
- [T02.11](tasks/E02/T02.11-migrate-research-decisions-status.md): Migrate research (R5/R6) and decisions (D1–D26), add `docs/STATUS.md`, and update spec/epics/workflow docs.
- [T02.12](tasks/E02/T02.12-suppress-ban-and-task-files.md): Ban `@Suppress` annotations via Konsist and migrate to one file per task.
- [T02.13](tasks/E02/T02.13-backlog-breakdown-and-definition-of-ready.md): Backlog breakdown, spec propagation, Definition of Ready, journal rules, and evidence rule.
- [T02.14](tasks/E02/T02.14-ban-raw-logging-in-main-sources.md): Ban raw logging in main sources via Konsist/detekt.

---

## E03 — Level A Storage & Single Write Path
- **Goal:** Implement local-first SQLDelight storage for Level A records (including optional `injection_site` on insulin records and `default_injection_site` in settings) with provenance deduplication, stream-ready columns, and a reactive DB change stream.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:core:data`
- **Depends on:** E01, E02
- **Done when:**
  - SQLDelight 2.x / Kotlin 2.3.0 compatibility spike passes (`T03.1`).
  - All Level A tables (glucose, insulin with optional `injection_site`, meals/components, food defaults, LLM cache, activity, insulin catalog, settings with optional `default_injection_site`) pass in-memory JVM SQLite tests.
  - Single write path (`raw -> plausibility -> dedup by (source, external_id) -> write`) prevents duplicate inserts and hides `IMPLAUSIBLE` from chart/analytics queries while retaining them in storage.
  - Reactive change stream emits on writes and `node scripts/check.js` passes.
- **Links:** [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [spec 3.1.1](spec.md#311-record-fields-level-a), [architecture 3.3 & 4](architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path), [ADR 0003](adr/0003-storage.md), [docs/specs/0003-core-data.md](specs/0003-core-data.md)

### Tasks
- [T03.1](tasks/E03/T03.1-sqldelight-kotlin-compatibility-spike.md): Verify SQLDelight 2.x compatibility with Kotlin 2.3.0 (spike).
- [T03.2](tasks/E03/T03.2-core-data-level-a-schema.md): Create `:core:data` Level A SQLDelight schema.
- [T03.3](tasks/E03/T03.3-core-data-repositories.md): Implement Level A repositories in `:core:data`.
- [T03.4](tasks/E03/T03.4-single-write-path-and-plausibility-filtering.md): Implement single ingestion write path and plausibility filtering.
- [T03.5](tasks/E03/T03.5-reactive-db-change-stream.md): Implement reactive `:core:data` DB change stream.
- [T03.6](tasks/E03/T03.6-cross-source-glucose-deduplication.md): Implement cross-source glucose deduplication.
- [T03.7](tasks/E03/T03.7-llm-cache-and-food-defaults-repositories.md): Implement `LlmRequestCacheRepository` and `FoodDefaultRepository`.

---

## E04 — Diary Use-Cases, History & Data Hygiene
- **Goal:** Deliver Level A diary business logic: manual logging (including optional `InjectionSite`), NFC pen import with optional default site, paginated 7-day history and search, record editing (including site edit/clear), quick time shifts, repeat meal, settings/insulin catalog, basal reminders, and automatic air-shot detection.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:diary`
- **Depends on:** E01, E03
- **Done when:**
  - JVM tests cover manual logging, NFC default site import, air-shot detection + manual override, 7-day pagination, search, site/record editing, ±10/30 min time shifts, repeat meal scaling, and basal reminder state.
  - All meal edits recalculate `kcal` deterministically via `:core:domain`.
  - `node scripts/check.js` passes with zero Level B/F dependencies.
- **Links:** [spec 3.1–3.3](spec.md#31-insulin-bolus-basal-and-nfc-smart-pens-level-a), [spec 4](spec.md#4-history-page-event-list-level-a-unexplained-rise-entries-are-level-f-full-only), [spec 5.1–5.2](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [architecture 2.2 & 3.2](architecture.md#22-module-catalog-kmp-vs-android), [docs/specs/0004-diary.md](specs/0004-diary.md)

### Tasks
- [T04.1](tasks/E04/T04.1-diary-scaffold-and-manual-logging.md): Scaffold `:diary` KMP module and manual logging use-cases.
- [T04.2](tasks/E04/T04.2-nfc-pen-import-and-default-site.md): Implement NFC smart-pen import use-case with optional default injection site.
- [T04.3](tasks/E04/T04.3-air-shot-detection-and-override.md): Implement automatic air-shot detection and manual override.
- [T04.4](tasks/E04/T04.4-history-pagination-and-search.md): Implement 7-day paginated history feed and Level A search.
- [T04.5](tasks/E04/T04.5-history-edit-time-shift-and-repeat-meal.md): Implement history editing, quick time shifts, and repeat meal.
- [T04.6](tasks/E04/T04.6-insulin-catalog-sites-and-basal-reminder.md): Implement insulin catalog, custom injection sites, and basal reminder state.
- [T04.7](tasks/E04/T04.7-level-f-history-extension-point.md): Define Level A history/timeline extension point for Level F events.

---

## E05 — AI Meal Analysis & Barcode Lookup
- **Goal:** Build the two-layer BYO-key LLM meal estimation pipeline (`LlmClient` + `MealVisionAnalyzer`) with safety guardrails, caching, and offline evals, plus `BarcodeFoodLookup` and meal draft composer. *(LLM adapter, structured output, and tool-calling tasks will be added during HW5.)*
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:meal-ai`
- **Depends on:** E01, E03
- **Done when:**
  - `FakeLlmClient` unit tests and safety evals verify Structured Output validation, macro bounds, deterministic `kcal` recomputation, rejection of insulin dosing advice, and zero glucose/PII transmission.
  - Request cache, validation retries, manual fallback, `BarcodeFoodLookup` (Open Food Facts + fallback port), and meal draft composer pass JVM tests.
  - `node scripts/check.js` passes.
- **Links:** [spec 3.2](spec.md#32-meals-level-a), [spec 7](spec.md#7-llm-integration-meal-analysis-from-photos-and-text-descriptions-level-a), [architecture 3.4](architecture.md#34-two-layer-llm-boundary-meal-ai), [ADR 0001](adr/0001-architecture-and-ai-boundary.md), [threat-model.md](security/threat-model.md), [docs/specs/0002-meal-ai.md](specs/0002-meal-ai.md)

### Tasks
- [T05.1](tasks/E05/T05.1-meal-ai-llm-client-port.md): Create `:meal-ai` KMP module with `LlmClient` transport port and `FakeLlmClient`.
- [T05.2](tasks/E05/T05.2-barcode-food-lookup-port.md): Define `BarcodeFoodLookup` port, `FoodProduct`, and `FakeBarcodeFoodLookup`.
- [T05.3](tasks/E05/T05.3-open-food-facts-ktor-adapter.md): Implement Open Food Facts Ktor adapter for `BarcodeFoodLookup`.
- [T05.4](tasks/E05/T05.4-meal-draft-composer-controller.md): Implement meal draft composer controller (manual, barcode, and defaults).

---

## E06 — Level A Ingestion & Platform Adapters
- **Goal:** Connect Level A external sources (Health Connect, Nightscout, xDrip+, NFC smart pens) and Android Keystore secret storage behind `:core:domain` ports.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:ingest:healthconnect`, `:ingest:nightscout`, `:ingest:xdrip`, `:platform:nfc-pen`, `:platform:keystore`
- **Depends on:** E01, E03
- **Done when:**
  - Nightscout Ktor `PullSource` passes JVM contract/parsing tests (malformed/untrusted payloads handled safely).
  - Android adapters compile against `:core:domain` ports, route all readings through `:core:data` single write path, and store BYO keys only via `SecureSecretStore`.
  - Edition fitness check and `node scripts/check.js` pass.
- **Links:** [spec 2.1](spec.md#21-glucose-data-sources-mixed-levels-a-f), [spec 3.1.2](spec.md#312-reading-smart-insulin-pens-via-nfc-level-a-mandatory-feature), [spec 3.5](spec.md#35-physical-activity-level-a), [architecture 2.2 & 3.3](architecture.md#22-module-catalog-kmp-vs-android), [threat-model.md](security/threat-model.md), [docs/specs/0005-ingestion-and-platform.md](specs/0005-ingestion-and-platform.md)

### Tasks
- [T06.1](tasks/E06/T06.1-ingest-nightscout-adapter.md): Implement `:ingest:nightscout` KMP `PullSource` adapter.
- [T06.2](tasks/E06/T06.2-platform-keystore-adapter.md): Implement `:platform:keystore` Android `SecureSecretStore` adapter.
- [T06.3](tasks/E06/T06.3-ingest-healthconnect-glucose.md): Implement `:ingest:healthconnect` glucose `PullSource` adapter.
- [T06.4](tasks/E06/T06.4-ingest-healthconnect-activity.md): Implement `:ingest:healthconnect` physical activity `PullSource` adapter.
- [T06.5](tasks/E06/T06.5-ingest-xdrip-adapter.md): Implement `:ingest:xdrip` Android broadcast `PushSource` adapter.
- [T06.6](tasks/E06/T06.6-platform-nfc-pen-adapter.md): Implement `:platform:nfc-pen` Android NFC smart-pen `PushSource` adapter.

---

## E07 — Level B Glycemic Analytics & Alerts
- **Goal:** Compute standard glycemic metrics (TIR/TBR/TAR/GMI, AGP percentiles), app-computed 5-minute delta/trend, threshold alerts, and the "no glucose data" alert strictly in `full` (subscribing to the `:core:data` DB change stream).
- **Level / Edition:** Level B (`full` only)
- **Modules:** `:insights`
- **Depends on:** E01, E02 (`T02.2` edition fitness check **must** be done before starting E07), E03
- **Done when:**
  - JVM tests verify TIR/TBR/TAR/GMI, AGP percentile bands, 5-minute delta/trend, threshold alerts, and "no glucose data" staleness alerts while excluding `IMPLAUSIBLE` readings.
  - Edition fitness check (`T02.2`) confirms `:app-store` and all Level A modules have zero dependency on `:insights`.
  - `node scripts/check.js` passes.
- **Links:** [spec 2.3](spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only), [spec 9.2](spec.md#92-level-b--full-only-keep-a-build-time-switch-for-level-b-for-future-flexibility--never-a-runtime-flag), [architecture 5](architecture.md#5-background-processing-and-data-flow), [ADR 0002](adr/0002-store-and-full-editions.md)

### Tasks
- [T07.1](tasks/E07/T07.1-insights-tir-gmi-and-agp.md): Scaffold `:insights` (Level B) and implement TIR/TBR/TAR/GMI and AGP analytics.
- [T07.2](tasks/E07/T07.2-insights-delta-and-trend.md): Implement app-computed 5-minute glucose delta and trend in `:insights`.
- [T07.3](tasks/E07/T07.3-insights-threshold-and-no-data-alerts.md): Implement Level B threshold alerts and "no glucose data" alert in `:insights`.

---

## E08 — Level F Data, Calibration & Physiological Model
- **Goal:** Audit physiological claims for evidence levels, add the isolated Level F SQLDelight database, WLS glucometer calibration, and personal physiological parameter estimation (body-weight $K_{\text{carb}}$, rolling per-site ISF, 4-phase per-site timings, IOB/COB, unexplained-rise detector).
- **Level / Edition:** Level F (`full` only)
- **Modules:** `:data-f`, `:calibration`, `:model`
- **Depends on:** E01, E02 (`T02.2` edition fitness check **must** be done before adding Level F modules), E03
- **Done when:**
  - Every physiological claim in `docs/spec.md` Section 6 carries an explicit evidence level (`T08.1`).
  - `:data-f` passes in-memory JVM SQLite tests with calibration/model tables strictly isolated from `:core:data`.
  - `:calibration` and `:model` pass deterministic JVM tests (WLS lag/flat-trend handling, $K_{\text{carb}}$, daily/rolling per-site ISF excluding air shots, 4-phase independent per-site timings, IOB/COB, unexplained-rise detection).
  - Edition fitness check and `node scripts/check.js` pass.
- **Links:** [spec 2.4](spec.md#24-calibrating-a-new-sensor-with-a-glucometer-level-f-full-only), [spec 3.4](spec.md#34-automatically-detected-unexplained-rise-events-level-f-full-only), [spec 6.1–6.5](spec.md#61-model-goal-and-concept-level-f-full-only), [architecture 4](architecture.md#4-storage-principles-sqldelight--sqlite), [ADR 0003](adr/0003-storage.md), [docs/research/README.md](research/README.md#evidence-levels-for-domain-claims)

### Tasks
- [T08.1](tasks/E08/T08.1-audit-spec-section-6-evidence-levels.md): Audit `docs/spec.md` Section 6 (and related sections) for domain-claim evidence levels.
- [T08.2](tasks/E08/T08.2-data-f-level-f-storage.md): Scaffold `:data-f` isolated Level F SQLDelight database.
- [T08.3](tasks/E08/T08.3-calibration-wls-engine.md): Implement `:calibration` WLS glucometer calibration engine.
- [T08.4](tasks/E08/T08.4-model-kcarb-isf-and-iob-cob.md): Implement `:model` $K_{\text{carb}}$, rolling per-site ISF, and IOB/COB.
- [T08.5](tasks/E08/T08.5-model-personal-insulin-timings.md): Implement `:model` 4-phase personal insulin timing estimation (per-site).
- [T08.6](tasks/E08/T08.6-model-unexplained-rise-detector.md): Implement `:model` 30-minute unexplained-rise detector.

---

## E09 — Level F Forecast Engine, What-if & Live Alerts
- **Goal:** Implement the pluggable, versioned `GlucoseForecastEngine` (3–4 h curve with confidence band and smooth inertia), non-dosing What-if simulation, backtesting, and predictive hypoglycemia alerts.
- **Level / Edition:** Level F (`full` only)
- **Modules:** `:forecast`
- **Depends on:** E07, E08
- **Done when:**
  - JVM tests verify 3–4 h forecast curves with confidence bands, backtesting replay, and 20–30 min predictive hypoglycemia alerts.
  - A JVM test for the forecast inertia scenario (carbs absorbed, insulin near peak action, glucose still rising) verifies the forecast curve turns smoothly without a sharp break, using the limits once settled by research.
  - What-if simulation tests enforce hard safety invariants: slider starts at `0`, never highlights/recommends a dose, only returns a simulated band, and never writes to the diary.
  - `node scripts/check.js` passes.
- **Links:** [spec 6.6–6.8](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [architecture 3.5](architecture.md#35-forecast-engine-forecast-level-f)

### Tasks
- [T09.1](tasks/E09/T09.1-forecast-engine-contract-and-backtesting.md): Define versioned `GlucoseForecastEngine` contract and backtesting harness.
- [T09.2](tasks/E09/T09.2-forecast-baseline-engine-and-inertia.md): Implement baseline 3–4 h physiological forecast engine with inertia.
- [T09.3](tasks/E09/T09.3-forecast-what-if-simulator.md): Implement non-dosing What-if simulation controller.
- [T09.4](tasks/E09/T09.4-forecast-predictive-hypo-alerts.md): Implement 20–30 min predictive hypoglycemia alert evaluator.

---

## E10 — Shared UI Foundations & Chart
- **Goal:** Establish the shared Level A Compose UI module (`:ui-core`, [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md)) with Material 3 theming, accessibility, multilingual localization (`en`/`ru`), unit formatting, the 3-day Compose `Canvas` glucose chart (with Level B/F overlay slots), and shared Level A screens. UI reads and writes exclusively through `:diary` and `:meal-ai` use-cases (never `:core:data` directly).
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:ui-core`
- **Depends on:** E01, E04, E05
- **Done when:**
  - `:ui-core` provides theme, accessibility baseline, string resource localization (`AppLocale`), unit formatting (`DisplayUnit`), 3-day Compose `Canvas` chart, and shared Level A screens with zero Level B/F dependencies.
  - Chart state/reducer tests verify 3-day windowing, pinch-to-zoom, `LO`/`HI` markers, `IMPLAUSIBLE` exclusion, and jump-to-date loading.
  - `node scripts/check.js` passes.
- **Links:** [spec 2.3](spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [spec 8.3](spec.md#83-multilingual-localization-level-a), [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md), [architecture 6](architecture.md#6-ui-and-verification-strategy)

### Tasks
- [T10.1](tasks/E10/T10.1-ui-core-theme-localization-and-formatting.md): Scaffold `:ui-core` with theme, accessibility, localization, and unit formatting.
- [T10.2](tasks/E10/T10.2-ui-core-glucose-chart-canvas.md): Implement Level A Compose `Canvas` glucose chart with overlay extension slots.
- [T10.3](tasks/E10/T10.3-ui-core-shared-level-a-screens.md): Implement shared Level A Compose screens (Diary, History, Meal Draft, Settings).

---

## E11 — Android Apps, Widget, Watch Server & Direct CGM
- **Goal:** Wire `:app-store` (Level A only) and `:app-full` (Levels A + B + F) thin composition roots, Glance home-screen widget, loopback `127.0.0.1` watch server, and `full`-only direct CGM reading.
- **Level / Edition:** Mixed (Level A for `:app-store`, `:platform:widget`, `:platform:watch-server`; Levels A + B + F for `:app-full` and `:cgm-direct`)
- **Modules:** `:app-store`, `:app-full`, `:platform:widget`, `:platform:watch-server`, `:cgm-direct`
- **Depends on:** E06, E07, E09, E10
- **Done when:**
  - Both `:app-store` and `:app-full` build and demo end-to-end (chart, diary, history, settings, meal AI draft, widget, read-only loopback `127.0.0.1` watch server).
  - Edition fitness check confirms `:app-store` contains zero Level B/F dependencies or permissions.
  - `node scripts/check.js` passes.
- **Links:** [spec 8](spec.md#8-widget-smartwatch-integration-and-localization-mixed-levels-a-b-f), [spec 9](spec.md#9-editions-store-and-full), [architecture 2.2 & 5–6](architecture.md#22-module-catalog-kmp-vs-android), [threat-model.md](security/threat-model.md)

### Tasks
- [T11.1](tasks/E11/T11.1-app-store-composition-root.md): Wire `:app-store` Level A composition root, DI, and ingestion scheduling.
- [T11.2](tasks/E11/T11.2-platform-widget-glance.md): Implement `:platform:widget` Jetpack Glance home-screen widget.
- [T11.3](tasks/E11/T11.3-platform-watch-server.md): Implement `:platform:watch-server` loopback `127.0.0.1` HTTP server.
- [T11.4](tasks/E11/T11.4-cgm-direct-libre2.md): Implement `:cgm-direct` Android direct CGM adapter (FreeStyle Libre 2).
- [T11.5](tasks/E11/T11.5-app-full-composition-root.md): Wire `:app-full` Levels A + B + F composition root and live loop.

---

## Pending Decisions
Undecided ideas and unapplied owner decisions live as `[idea]` and `[decided]` entries in [docs/journal.md](journal.md) (`grep "\[idea\]\|\[decided\]" docs/journal.md`).
