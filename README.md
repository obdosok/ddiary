# ddiary

A personal diabetes diary, analytics, and physiological modeling application for people living with **Type 1 Diabetes (T1D)**.

`ddiary` brings together blood glucose readings, meals, insulin doses, and physical activity into a single unified timeline. It is built in two Gradle-separated editions (see [docs/spec.md](docs/spec.md)):
- **`store` edition (`:app-store`)**: A clean personal diary and passive data viewer (Health Connect, Nightscout, xDrip+ broadcast, manual logs, NFC pen dose log, barcode lookup, AI meal macro estimation, basal reminders, activity, widget/watch display) without glucose/dose interpretation.
- **`full` edition (`:app-full`)**: Includes everything in `store` plus glycemic analytics (TIR/TBR/GMI, AGP), direct CGM reading (FreeStyle Libre 2), glucometer calibration, personal ISF & insulin timing estimation, physiological glucose forecasting, IOB/COB, What-if insulin simulation, and alerts.

> **Medical Disclaimer:** `ddiary` (in both `store` and `full` editions) is **not** a medical device, does not provide medical advice, and must not be used for automated insulin dosing or clinical decision-making. Always consult your healthcare provider before adjusting your therapy.

---

## Project Overview

`ddiary` is written from scratch as a standalone app, built first for the author's own daily use and also serving as a course and portfolio project.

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

**Hierarchy (higher level wins; changes flow top-down):**
[docs/spec.md](docs/spec.md) *(what the system does; main source)* → [docs/architecture.md](docs/architecture.md) + [docs/adr/](docs/adr/) *(how it is built, components `C01`–`C11`; ADRs = why)* → `docs/specs/` *(per-module detail)* → [docs/epics.md](docs/epics.md) *(vertical feature epics & delivery order)* → [docs/tasks/](docs/tasks/) *(work under `docs/tasks/<component>/`)*.

- [docs/research/](docs/research/) — technical and regulatory research backing the spec and ADRs
- [docs/security/threat-model.md](docs/security/threat-model.md) — LLM threat model and trust boundaries
- [docs/adr/](docs/adr/) — architectural decision records ([ADR 0001](docs/adr/0001-architecture-and-ai-boundary.md), [ADR 0002](docs/adr/0002-store-and-full-editions.md), [ADR 0003](docs/adr/0003-storage.md))
- `README.md` — summary of the spec; [AGENTS.md](AGENTS.md) — how agents work; [docs/journal.md](docs/journal.md) — project log and inbox; [docs/STATUS.md](docs/STATUS.md) — where we are now

---

## Delivery Roadmap

`ddiary` is developed as a 5-week AI-assisted engineering project (**Variant 4 — Bring Your Own Project**, **Variant 2 — Local-First Companion** archetype).

The single source of truth for vertical feature delivery order, epic acceptance scenarios, and epic-to-task membership is **[docs/epics.md](docs/epics.md)**:
- **`EP01` Walking skeleton:** `:app-store` installs on the phone with manual glucose entry through every layer, edition fitness check, and APK build in CI.
- **`EP02a` App shell & diary:** Home, navigation, the ＋ composer, insulin (with injection site and side), manual glucose, 7-day history, search, editing, and the basal reminder.
- **`EP02b` Manual meals:** composite meals, food library, suggestions, favourites, and Repeat meal.
- **`EP03` Real data & chart:** first local companion source (glucose, insulin, meals), the chart (6-hour default view over 3 loaded days), and localization.
- **`EP04` Meal AI:** BYO-key LLM meal estimator and meal draft composer screen.
- **`EP05` Full edition:** `:app-full` with Level B TIR/AGP analytics and alerts.
- **Later epics (blocked on research):** direct CGM, glucometer calibration, physiological model, and forecast / What-if / predictive alerts.

---

## Project Status

Current delivery order lives in [docs/epics.md](docs/epics.md), and individual task files and status live in [docs/tasks/](docs/tasks/).

### Running Checks Locally

One-time setup to enable the tracked pre-commit hook:

```bash
git config core.hooksPath .githooks
```

Run all checks offline with no API key (see [AGENTS.md — Commands](AGENTS.md#commands)):

```bash
node scripts/check.js
# or on Unix / Git Bash:
./scripts/check.sh
```

For live LLM runs against OpenAI, Anthropic Claude, or local Ollama, see [tools/meal-ai-cli/README.md](tools/meal-ai-cli/README.md).
