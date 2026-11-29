# ddiary

A personal diabetes diary and retrospective analytics application for people living with **Type 1 Diabetes (T1D)**.

`ddiary` brings together blood glucose readings, meals, insulin doses, and physical activity into a single unified timeline so you can see the full picture and retrospectively analyze how your body responds to insulin, food, and exercise.

> **Medical Disclaimer:** `ddiary` is a personal data logging and retrospective analysis tool. It is **not** a medical device, does not provide medical advice, and must not be used for automated insulin dosing or clinical decision-making. Always consult your healthcare provider before adjusting your therapy.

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

## Course Track & 5-Week Roadmap

`ddiary` is also developed as a 5-week AI-assisted engineering project:
- **Track:** **Variant 4 — Bring Your Own Project**, following the **Variant 2 — Local-First Companion** archetype (on-device privacy-first storage with hybrid cloud/local AI capabilities).
- **Architecture & Stack:** Kotlin Multiplatform (`shared/`) core, Android MVP (`androidApp/` with Jetpack Compose), local-first SQLite storage with stream-ready sync metadata, and a provider-agnostic BYO-key LLM client. See [AGENTS.md](AGENTS.md) for full architectural conventions.

### Weeks 1–2: Engineering Foundation & Core Quality
- **Week 1 (Scaffold & Setup):** Repository setup, [AGENTS.md](AGENTS.md) & [CLAUDE.md](CLAUDE.md), destructive-command safety hooks, unified verification script (`node scripts/check.js`), and minimal Kotlin Multiplatform `shared/` scaffold with JVM domain smoke tests (`Macronutrients`, `GlucoseValue`).
- **Week 2 (Engineering Quality & TDD Core):** Build the pure `shared/domain` and `shared/data` core test-first on JVM (`./gradlew :shared:jvmTest`, fast feedback without an Android emulator): core models (`GlucoseReading`, `MealEntry`, `InsulinDose`, `ActivityMetric`), UTC + local offset handling, provenance-based deduplication, local-first SQLite schema with sync metadata, basic retrospective analytics (ISS/ISF, post-meal curves), and security/architecture audit.

### Weeks 3–5: AI Modules, MCP, Evals & Production Readiness
- **Week 3 (Multimodal LLM API & Retrospective RAG):** Implement `MealVisionAnalyzer` using multimodal LLM APIs with strict Structured Outputs (JSON Schema) and Human-in-the-Loop review drafts. Build a local index / RAG layer over personal diary history for retrospective natural-language queries (e.g., *"how did pasta + evening walks affect my glucose over the last 3 months?"*).
- **Week 4 (Agents, MCP & Evals):** Expose a read-only MCP server over the local-first SQLite diary (`get_glucose_window`, `find_similar_meals`, `get_isf_summary`) wired into a multi-step retrospective analysis agent. Build a golden evaluation dataset (20–30 meal photos and diary scenarios) and run automated Evals: carbohydrate MAE, JSON Schema validity, deterministic calorie consistency, and a **safety eval** verifying the model never outputs insulin dosing advice.
- **Week 5 (Production Readiness):** Add privacy/PII filtering before external LLM calls, tracing/observability, response caching, token budget limits, multi-provider fallbacks, prompt-injection hardening, offline resilience, and a minimal Android Compose demo tying the core together.

---

## Project Status

- **Completed (Week 1):** Architecture locked in ([AGENTS.md](AGENTS.md)), agent safety hooks & skills configured, minimal Kotlin Multiplatform `shared/` module scaffolded with passing JVM smoke tests, and unified verification script (`node scripts/check.js`).
- **Next (Week 2):** Expand `shared/domain` models, provenance deduplication, local-first SQLite storage, and retrospective analytics via TDD.

### Running Checks Locally

```bash
node scripts/check.js
# or on Unix / Git Bash:
./scripts/check.sh
```
