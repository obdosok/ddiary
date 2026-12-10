# Epics & Delivery Plan (`ddiary`)

Single source of truth for delivery order and milestones. Functional requirements live in [docs/spec.md](spec.md), module boundaries in [docs/architecture.md](architecture.md), decisions in [docs/adr/](adr/), and security boundaries in [docs/security/threat-model.md](security/threat-model.md).

Only **E01** and **E02** are broken into tasks; later epics get task breakdowns when started.

---

## E01 — Core Domain Foundations
- **Goal:** Establish `:core:domain` with explicit T1D domain types, plausibility hygiene, deterministic macro math, and core ports with zero platform dependencies.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:core:domain`
- **Depends on:** none
- **Done when:**
  - All `:core:domain` types and ports compile in `commonMain` with zero Android/external dependencies.
  - Fast JVM unit tests cover all boundaries and invalid inputs via `node scripts/check.js`.
  - No raw ambiguous glucose floats or non-deterministic calorie math exist in `:core:domain`.
- **Links:** [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [spec 3.2](spec.md#32-meals-level-a), [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [architecture 3.1–3.3](architecture.md#31-core-domain-types-coredomain), [docs/specs/0001-core-domain.md](specs/0001-core-domain.md)

### Tasks
- [x] **T01.1:** Rename `:shared` to `:core:domain` — `:core:domain:jvmTest` passes with existing `GlucoseValue` and `Macronutrients` smoke tests.
- [x] **T01.2:** Implement glucose plausibility classification (`RawGlucoseReading`, `GlucoseSourceFlag`, `GlucosePlausibilityStatus`, `classifyGlucosePlausibility`) — unit tests verify `OK` (`30..500`), `IMPLAUSIBLE` (out-of-range, `<= 0`, `NaN`, `±Infinity`), and `LO`/`HI` flags without throwing.
- [x] **T01.3:** Fix `GlucoseValue` `mmol/L` rounding behavior — unit tests verify exact canonical `mg/dL` preservation and expected `mmol/L` conversion/rounding at boundary values.
- [ ] **T01.4:** Add `EventTime` (UTC epoch ms + UTC offset seconds) — unit tests verify local time-of-day derivation across timezone/DST shifts and reject invalid offsets.
- [ ] **T01.5:** Add `SourceId` value type with known-source constants — unit tests verify non-blank validation and extensibility without editing an enum.
- [ ] **T01.6:** Add composite meal and portion-scaling math (`MealComponent`, proportional scaling, deterministic `kcal`) — unit tests verify totals and `kcal = carbs * 4 + protein * 4 + fat * 9` across edits and scaling.
- [ ] **T01.7:** Define core port interfaces (`PullSource`, `PushSource`, `SecureSecretStore`) — compiles cleanly in `commonMain` and is exercised by a minimal fake in `commonTest`.
- [x] **T01.8:** Add `ApiKey` secret-masking value type in `:core:domain` — unit and negative tests verify blank/whitespace/control-character rejection with static error messages, `toString()` masking (`"ApiKey(***)"`), value equality, and updated docs.

---

## E02 — Harness v2: Module, Static Analysis & Docs Fitness
- **Goal:** Automate architectural, static-analysis, and documentation invariants in `scripts/check.js` and CI before adding further modules.
- **Level / Edition:** Cross-cutting (enforces A / B / F boundaries; `store` + `full`)
- **Modules:** Build & verification scripts (`build.gradle.kts`, `scripts/check.js`, `.github/workflows/check.yml`, `AGENTS.md`)
- **Depends on:** E01
- **Done when:**
  - `node scripts/check.js` runs JVM tests across all Gradle modules, edition fitness checks, Kotlin static analysis, and docs consistency checks.
  - Deliberate violations (Level A → B/F dependency, lint/SAST issue, broken doc link, or invalid ADR status) fail `node scripts/check.js`; an architecture edit without an ADR edit prints a warning.
  - Code comment rule is documented in `AGENTS.md`.
- **Links:** [architecture 2.3](architecture.md#23-edition-dependency-rule-and-fitness-check), [ADR 0002](adr/0002-store-and-full-editions.md), [AGENTS.md](../AGENTS.md)

### Tasks
- [x] **T02.1:** Run all-module JVM tests from `scripts/check.js` — adding a failing test in any KMP module causes `node scripts/check.js` to fail.
- [ ] **T02.2:** Add Gradle edition-boundary fitness check — verifies `:app-store` and all Level A modules have zero direct or transitive dependencies on Level B or F; verified with a failing negative test.
- [x] **T02.3:** Add Kotlin static analysis/SAST via `detekt` *(requires explicit human approval for plugin dependency and `gradle/verification-metadata.xml` update when starting)* — `node scripts/check.js` runs `detekt` and fails on a deliberate violation.
- [x] **T02.4:** Add docs consistency check wired into `scripts/check.js` — fails on broken relative links/anchors or invalid ADR status headers; warns (never fails) on `docs/architecture.md` changes without an accompanying ADR change.
- [x] **T02.5:** Document the code comment rule in `AGENTS.md` (comments only for non-obvious "why", linked to a spec/ADR) — rule present in `AGENTS.md` and checked in review.
- [x] **T02.6:** Verify the gitleaks download in `.github/workflows/check.yml` against the release `checksums.txt` via `sha256sum` — a tampered or mismatched archive fails the CI job before gitleaks runs.
- [x] **T02.7:** Add a PR size check in CI (`pull_request`): count added + deleted lines against the base branch, excluding generated/lock files (e.g. `gradle/verification-metadata.xml`); warn (not fail) above 400 lines. The same script is runnable locally so an agent can check before pushing — a PR over 400 lines shows a warning in the CI log.
- [x] **T02.8:** Adapt the `agent-loop` and `planning-and-task-breakdown` skills to this repository — single source of tasks in `docs/epics.md` / `docs/specs/` / `docs/adr/`, `node scripts/check.js` quality gate, owner hand-off without pushing, and `AGENTS.md` Workflow link.
- [ ] **T02.9:** Adapt the `pull-request` skill to the owner-pushes rule (approach to be decided).
- [x] **T02.10:** Add `:arch-test` Konsist architectural boundary tests, mark ADRs 0001–0003 Accepted, and update `docs/architecture.md` and `AGENTS.md`.
- [x] **T02.11:** Migrate research (R5/R6) and decisions (D1–D26), add `docs/STATUS.md`, and update spec/epics/workflow docs — `docs/research/` (README + migrated R5/R6), `docs/decisions.md`, `docs/STATUS.md`, ADR "Based on research" fields, `AGENTS.md` & `agent-loop` status rules, `docs/spec.md` (forecast inertia, D10 no-data alert, injection sites, Section 10), and `docs/epics.md` (E09 Done when + Pending Decisions) are updated; `docs/_import/` is deleted and uncommitted; `node scripts/check.js` passes.

---

## E03 — Level A Storage & Single Write Path
- **Goal:** Implement local-first SQLDelight storage for Level A records with provenance deduplication, stream-ready columns, and a reactive DB change stream.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:core:data`
- **Depends on:** E01, E02
- **Done when:**
  - All Level A tables (glucose, insulin, meals/components, food defaults, LLM cache, activity, settings) pass in-memory JVM SQLite tests.
  - Single write path (`raw -> plausibility -> dedup by (source, external_id) -> write`) prevents duplicate inserts and hides `IMPLAUSIBLE` from chart/analytics queries while retaining them in storage.
  - Reactive change stream emits on writes and `node scripts/check.js` passes.
- **Links:** [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a), [architecture 3.3 & 4](architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path), [ADR 0003](adr/0003-storage.md)

---

## E04 — Diary Use-Cases, History & Data Hygiene
- **Goal:** Deliver Level A diary business logic: manual logging, paginated 7-day history and search, quick time shifts, repeat meal, settings/insulin catalog, basal reminders, and automatic air-shot detection.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:diary`
- **Depends on:** E01, E03
- **Done when:**
  - JVM tests cover air-shot detection + manual override, 7-day pagination, search, ±10/30 min time shifts, repeat meal scaling, and basal reminder state.
  - All meal edits recalculate `kcal` deterministically via `:core:domain`.
  - `node scripts/check.js` passes with zero Level B/F dependencies.
- **Links:** [spec 3.1–3.3](spec.md#31-insulin-bolus-basal-and-nfc-smart-pens-level-a), [spec 4](spec.md#4-history-page-event-list-level-a-unexplained-rise-entries-are-level-f-full-only), [spec 5.1–5.2](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [architecture 2.2 & 3.2](architecture.md#22-module-catalog-kmp-vs-android)

---

## E05 — AI Meal Analysis & Barcode Lookup
- **Goal:** Build the two-layer BYO-key LLM meal estimation pipeline (`LlmClient` + `MealVisionAnalyzer`) with safety guardrails, caching, and offline evals, plus `BarcodeFoodLookup`.
- **Level / Edition:** Level A (`store` + `full`)
- **Modules:** `:meal-ai`
- **Depends on:** E01, E03
- **Done when:**
  - `FakeLlmClient` unit tests and safety evals verify Structured Output validation, macro bounds, deterministic `kcal` recomputation, rejection of insulin dosing advice, and zero glucose/PII transmission.
  - Request cache, validation retries, manual fallback, and `BarcodeFoodLookup` (Open Food Facts + fallback port) pass JVM tests.
  - `node scripts/check.js` passes.
- **Links:** [spec 3.2](spec.md#32-meals-level-a), [spec 7](spec.md#7-llm-integration-meal-analysis-from-photos-and-text-descriptions-level-a), [architecture 3.4](architecture.md#34-two-layer-llm-boundary-meal-ai), [ADR 0001](adr/0001-architecture-and-ai-boundary.md), [threat-model.md](security/threat-model.md), [docs/specs/0002-meal-ai.md](specs/0002-meal-ai.md)

### Tasks
- [x] **T05.1:** Create `:meal-ai` KMP module with `LlmClient` transport port (`LlmImage`, `LlmRequest`, `LlmResponse`, `LlmClient`), deterministic `FakeLlmClient` with contract tests in `commonTest`, and docs updates (`docs/architecture.md`, `ADR 0001`).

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
- **Links:** [spec 2.1](spec.md#21-glucose-data-sources-mixed-levels-a-f), [spec 3.1.2](spec.md#312-reading-smart-insulin-pens-via-nfc-level-a-mandatory-feature), [spec 3.5](spec.md#35-physical-activity-level-a), [architecture 2.2 & 3.3](architecture.md#22-module-catalog-kmp-vs-android), [threat-model.md](security/threat-model.md)

---

## E07 — Level B Glycemic Analytics & Alerts
- **Goal:** Compute standard glycemic metrics (TIR/TBR/TAR/GMI, AGP percentiles), app-computed 5-minute delta/trend, and threshold alerts strictly in `full`.
- **Level / Edition:** Level B (`full` only)
- **Modules:** `:insights`
- **Depends on:** E01, E02, E03
- **Done when:**
  - JVM tests verify TIR/TBR/GMI, AGP percentile bands, 5-minute delta/trend, and threshold alert logic while excluding `IMPLAUSIBLE` readings.
  - Edition fitness check confirms `:app-store` and all Level A modules have zero dependency on `:insights`.
  - `node scripts/check.js` passes.
- **Links:** [spec 2.3](spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only), [spec 9.2](spec.md#92-level-b--full-only-keep-a-build-time-switch-for-level-b-for-future-flexibility--never-a-runtime-flag), [ADR 0002](adr/0002-store-and-full-editions.md)

---

## E08 — Level F Data, Calibration & Physiological Model
- **Goal:** Add the isolated Level F SQLDelight database, WLS glucometer calibration, and personal physiological parameter estimation (body-weight $K_{\text{carb}}$, rolling ISF, 4-phase timings, IOB/COB, unexplained-rise detector).
- **Level / Edition:** Level F (`full` only)
- **Modules:** `:data-f`, `:calibration`, `:model`
- **Depends on:** E01, E02, E03
- **Done when:**
  - `:data-f` passes in-memory JVM SQLite tests with calibration/model tables strictly isolated from `:core:data`.
  - `:calibration` and `:model` pass deterministic JVM tests (WLS lag/flat-trend handling, $K_{\text{carb}}$, daily/rolling ISF excluding air shots, 4-phase independent timings, IOB/COB, unexplained-rise detection).
  - Edition fitness check and `node scripts/check.js` pass.
- **Links:** [spec 2.4](spec.md#24-calibrating-a-new-sensor-with-a-glucometer-level-f-full-only), [spec 3.4](spec.md#34-automatically-detected-unexplained-rise-events-level-f-full-only), [spec 6.1–6.5](spec.md#61-model-goal-and-concept-level-f-full-only), [architecture 4](architecture.md#4-storage-principles-sqldelight--sqlite), [ADR 0003](adr/0003-storage.md)

---

## E09 — Level F Forecast Engine, What-if & Live Alerts
- **Goal:** Implement the pluggable, versioned `GlucoseForecastEngine` (3–4 h curve with confidence band), non-dosing What-if simulation, backtesting, and predictive hypoglycemia alerts.
- **Level / Edition:** Level F (`full` only)
- **Modules:** `:forecast`
- **Depends on:** E07, E08
- **Done when:**
  - JVM tests verify 3–4 h forecast curves with confidence bands, backtesting replay, and 20–30 min predictive hypoglycemia alerts.
  - A JVM test for the forecast inertia scenario (carbs absorbed, insulin near peak action, glucose still rising) verifies the forecast curve turns smoothly without a sharp break, using the limits once settled by research.
  - What-if simulation tests enforce hard safety invariants: slider starts at `0`, never highlights/recommends a dose, only returns a simulated band, and never writes to the diary.
  - `node scripts/check.js` passes.
- **Links:** [spec 6.6–6.8](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [architecture 3.5](architecture.md#35-forecast-engine-forecast-level-f)

---

## E10 — Android Apps, Widget, Watch Server & Direct CGM
- **Goal:** Wire `:app-store` (Level A only) and `:app-full` (Levels A + B + F) Compose UIs, multilingual localization, Glance widget, loopback `127.0.0.1` watch server, and `full`-only direct CGM reading.
- **Level / Edition:** Mixed (Level A for `:app-store`; Levels A + B + F for `:app-full`)
- **Modules:** `:app-store`, `:app-full`, `:platform:widget`, `:platform:watch-server`, `:cgm-direct`
- **Depends on:** E04, E05, E06, E07, E09
- **Done when:**
  - Both `:app-store` and `:app-full` build and demo end-to-end (chart, diary, history, settings, meal AI draft, widget, read-only loopback `127.0.0.1` watch server).
  - Edition fitness check confirms `:app-store` contains zero Level B/F dependencies or permissions.
  - `node scripts/check.js` passes.
- **Links:** [spec 2.3](spec.md#23-chart-display-current-trend-and-navigation-mixed-levels-a-b-f), [spec 8](spec.md#8-widget-smartwatch-integration-and-localization-mixed-levels-a-b-f), [spec 9](spec.md#9-editions-store-and-full), [architecture 2.2 & 5–6](architecture.md#22-module-catalog-kmp-vs-android), [threat-model.md](security/threat-model.md)

---

## Pending Decisions
Items excluded from epics until open questions are resolved:
- **Natural-language queries / RAG / MCP over personal diary history:** Blocked by [spec 7.4](spec.md#74-safety-privacy-and-resilience-level-a) (never send glucose history or PII to an external LLM) and [threat-model.md](security/threat-model.md) (Lethal Trifecta). Requires a separate architectural decision (e.g., strictly on-device model vs explicit opt-in boundary) before scoping an epic.
- **Quantitative model & protocol thresholds:** Flat-trend/steady-rise thresholds, WLS calibration bounds, hypoglycemia alert cooldowns, ISF "dirty day" rules, air-shot window, gastric emptying defaults, watch server & `MealVisionAnalyzer` JSON schemas, and primary chart activity metric — see [docs/spec.md Section 10](spec.md#10-open-questions-for-the-next-iteration).
- **Deferred architecture choices:** Gradle build-time switch for Level B, widget/watch IPC details, `:core:data`/`:data-f` backup coordination, `MealVisionAnalyzer` operational limits, and optional shared Level A UI module — see [docs/architecture.md Section 7](architecture.md#7-open-questions).
- **"System 1" layer:** A cheap LLM pre-check before the heavy meal model; meal-history matching stays strictly on-device (Lethal Trifecta). Needs ADR 0004, after HW5.
- **External agent memory:** Whether we need it and what goes there (orchestrator run logs, cross-project rules); candidate: Basic Memory MCP. Never health data, PII, or keys/secrets.
