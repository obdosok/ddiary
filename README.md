# ddiary

A personal diabetes diary, analytics, and physiological modeling application for people living with **Type 1 Diabetes (T1D)**.

`ddiary` brings together blood glucose readings, meals, insulin doses, and physical activity into a single unified timeline. It is built in two Gradle-separated editions (see [docs/spec.md](docs/spec.md)):
- **`store` edition (`:app-store`)**: A clean personal diary and passive data viewer (Health Connect, Nightscout, xDrip+ broadcast, manual logs, NFC pen dose log, barcode lookup, AI meal macro estimation, basal reminders, activity, widget/watch display) without glucose/dose interpretation.
- **`full` edition (`:app-full`)**: Includes everything in `store` plus glycemic analytics (TIR/TBR/GMI, AGP), direct CGM reading (FreeStyle Libre 2), glucometer calibration, personal ISF & insulin timing estimation, physiological glucose forecasting, IOB/COB, What-if insulin simulation, and alerts.

> **Medical Disclaimer:** `ddiary` (in both `store` and `full` editions) is **not** a medical device, does not provide medical advice, and must not be used for automated insulin dosing or clinical decision-making. Always consult your healthcare provider before adjusting your therapy.

---

## Project Overview

Managing T1D involves balancing many interacting factors every day. Data is often scattered across separate apps (CGM viewers, smart pen apps, fitness trackers, food logs), making it hard to spot patterns.

`ddiary` aims to solve this by:
1. **Aggregating all relevant signals** — glucose, nutrition, insulin, and biometrics — into one place.
2. **Reducing logging friction** — using NFC pen reads, Health Connect sync, CGM/Nightscout integrations, and photo-based AI meal estimation.
3. **Enabling retrospective self-analysis** — correlating meals, insulin, and activity with glucose curves to understand your personal parameters over time.

---

## Core Features

### 1. Blood Glucose Tracking & Visualization
- **Multiple Data Sources** *(designed to stay extensible and up to date)*:
  - **Manual entry** from a blood glucose meter (glucometer / fingerstick).
  - **CGM data** (direct or companion integrations, e.g., Dexcom, FreeStyle Libre / LibreLinkUp, xDrip+, Juggluco).
  - **Third-party health & diabetes platforms**, including **Google Health Connect** and **Nightscout**.
- **Interactive Glucose Chart**: View historical glucose curves across customizable time ranges, overlaid with meals, insulin doses, and physical activity events.

### 2. Meal & Nutrition Logging (with AI Photo Analysis)
- Log **what** and **when** you ate, including:
  - Meal description
  - Carbohydrates (g), fat (g), and protein (g)
  - **Automatic calorie (kcal) calculation** derived from macronutrients (`4 kcal/g` carbs, `4 kcal/g` protein, `9 kcal/g` fat)
- **AI-Assisted Meal Estimation**: Take or attach a photo of a meal to send to an external multimodal LLM, which analyzes the image and returns a meal description and estimated carbs, fat, protein, and calories for you to review and save.

### 3. Insulin Logging
- Record insulin administrations with **timestamp**, **insulin type** (e.g., rapid-acting / bolus, long-acting / basal), and **dose (units)**.
- **Input Methods**:
  - **Manual entry**
  - **NFC Smart Pen reading** directly via phone NFC (e.g., compatible smart insulin pens such as NovoPen 6 / NovoPen Echo Plus)

### 4. Physical Activity & Biometrics
- Automatically collect physical health data available in **Google Health Connect**, including:
  - Heart rate
  - Steps
  - Workouts and other available physical activity metrics

### 5. Retrospective Personal Analysis
Using the combined timeline of glucose, meals, insulin, and physical activity, `ddiary` helps you retrospectively inspect and refine your personal parameters, such as:
- **Insulin Sensitivity (ISS / ISF)** across different times of day or activity levels
- **Insulin timings** (onset, peak action, duration, and pre-bolus timing)
- **Meal impact & glycemic response** (how specific foods and carb/fat/protein ratios affect glucose peaks, timing, and delayed rises)
- **Exercise & heart-rate effects** on glucose trends during and after activity

---

## Documentation

- [docs/spec.md](docs/spec.md) — functional specification and edition levels (`store` = Level A; `full` = Levels A + B + F)
- [docs/architecture.md](docs/architecture.md) — Gradle modules, ports, dependency rules, and storage principles
- [docs/adr/](docs/adr/) — architectural decision records ([ADR 0001](docs/adr/0001-architecture-and-ai-boundary.md), [ADR 0002](docs/adr/0002-store-and-full-editions.md), [ADR 0003](docs/adr/0003-storage.md))
- [docs/security/threat-model.md](docs/security/threat-model.md) — LLM threat model and trust boundaries
- [AGENTS.md](AGENTS.md) — engineering rules and verification commands

---

## Course Track & 5-Week Roadmap

`ddiary` is also developed as a 5-week AI-assisted engineering project:
- **Track:** **Variant 4 — Bring Your Own Project**, following the **Variant 2 — Local-First Companion** archetype (on-device privacy-first storage with hybrid cloud/local AI capabilities).
- **Architecture & Stack:** Kotlin Multiplatform core modules (`:core:domain`, `:core:data`, `:diary`, `:meal-ai`, `:insights`, `:data-f`, `:model`, `:forecast`, `:calibration`), Android adapter/composition-root modules (`:app-store`, `:app-full`), local-first SQLDelight storage with separate Level A / Level F databases, and a two-layer provider-agnostic BYO-key LLM boundary. See [docs/architecture.md](docs/architecture.md) and [docs/adr/](docs/adr/).

### Weeks 1–2: Engineering Foundation & Core Quality
- **Week 1 (Scaffold & Setup):** Repository setup, [AGENTS.md](AGENTS.md) & [CLAUDE.md](CLAUDE.md), destructive-command safety hooks, unified verification script (`node scripts/check.js`), initial KMP `:core:domain` scaffold with JVM smoke tests (`Macronutrients`, `GlucoseValue`), functional spec ([docs/spec.md](docs/spec.md)), architecture ([docs/architecture.md](docs/architecture.md)), and ADRs ([docs/adr/](docs/adr/)).
- **Week 2 (Module Skeleton & Level A TDD Core):** Set up the planned Gradle modules and automated edition dependency fitness check; build Level A core modules (`:core:domain`, `:core:data`, `:diary`) test-first on JVM — core models, `Instant` + UTC offset, `SourceId`, glucose plausibility validation (`30–500 mg/dL`, `LO`/`HI`/`IMPLAUSIBLE`), provenance deduplication, Level A SQLDelight schema, air-shot detection, history/search, repeat meal, and basal reminder logic.

### Weeks 3–5: AI Module, Analytics/Modeling (`full`), Evals & Production Readiness
- **Week 3 (Two-Layer LLM Meal Analysis & Barcode Lookup):** Implement `:meal-ai` (`LlmClient` Ktor adapters + `FakeLlmClient`, `MealVisionAnalyzer` with Structured Outputs JSON Schema, composite meal components, guardrails, validation retries, request cache, manual fallback) and `BarcodeFoodLookup` (Open Food Facts + fallbacks). Build golden evaluation datasets (meal photos/text) and automated safety evals verifying deterministic kcal math and zero insulin dosing advice.
- **Week 4 (Level B & F Modules — `full` Edition):** Build `:insights` (TIR/TBR/GMI, AGP, app-computed delta/trend, threshold alerts), `:data-f` (Level F SQLDelight DB), `:calibration` (WLS glucometer calibration), `:model` (body-weight $K_{\text{carb}}$, daily/rolling ISF, 4-phase personal timings, IOB/COB, unexplained rise detector), and `:forecast` (`GlucoseForecastEngine`, 3–4 h confidence band, What-if slider, predictive hypoglycemia alerts). *(Note: natural-language RAG / MCP queries over personal diary history are **TBD, decision pending**, as sending glucose history to an external LLM currently conflicts with [docs/spec.md Section 7.4](docs/spec.md#74-safety-privacy-and-resilience-level-a).)*
- **Week 5 (Android Adapters, Resilience & Demo):** Wire `:ingest:healthconnect`, `:ingest:nightscout`, `:ingest:xdrip`, `:platform:nfc-pen`, `:platform:keystore`, `:platform:widget`, `:platform:watch-server`, and `:cgm-direct` into `:app-store` and `:app-full` Compose demos; harden offline resilience, LLM image compression/caching/token budgets, and run full verification.

---

## Project Status

- **Completed (Week 1):** Functional specification ([docs/spec.md](docs/spec.md)), architectural blueprint ([docs/architecture.md](docs/architecture.md)), proposed ADRs ([docs/adr/](docs/adr/)), agent safety hooks & skills, minimal KMP `:core:domain` scaffold with passing JVM smoke tests, and unified verification script (`node scripts/check.js`).
- **Next (Week 2):** Create the planned Gradle module skeleton + edition fitness check, and build Level A `:core:domain`, `:core:data`, and `:diary` via TDD.

### Running Checks Locally

One-time setup to enable the tracked pre-commit hook:

```bash
git config core.hooksPath .githooks
```

Run all checks (secret scan via `gitleaks`, hook tests, and KMP JVM tests):

```bash
node scripts/check.js
# or on Unix / Git Bash:
./scripts/check.sh
```
