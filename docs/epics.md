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
- **Tasks:** *(To be filled in `T02.16`.)*

---

## EP02 — Manual Diary

- **Status:** open
- **Goal:** Complete manual Level A diary workflows on `:app-store`: manual insulin logging (with optional `InjectionSite` and insulin catalog), manual/composite meal logging with deterministic `kcal`, 7-day paginated history and search, and record editing (including quick time shifts, repeat meal, and site edit/clear).
- **Components touched:** `C01`, `C03`, `C04`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; log a bolus dose with an injection site, a basal dose, and a multi-component meal; verify all entries appear in the 7-day history list, search finds the meal, editing a meal component recalculates `kcal` deterministically, and editing/clearing the injection site persists across restart.
- **Tasks:** *(To be filled in `T02.16`.)*

---

## EP03 — Real Data & 3-Day Chart

- **Status:** open
- **Goal:** Connect the first real source of glucose, insulin, and meals (a local companion app on the same phone; details come in `T02.17`), render the 3-day Compose `Canvas` glucose chart with event markers (`LO`/`HI` shown, `IMPLAUSIBLE` hidden), and enable multilingual localization (`en`/`ru`) and unit formatting (`mg/dL` / `mmol/L`).
- **Components touched:** `C03`, `C04`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone alongside the local companion source; ingest real glucose, insulin, and meal data through `:core:data`'s single write path; verify the 3-day chart displays the curve and event icons, pinch-to-zoom and jump-to-date work, and switching locale (`en`/`ru`) and units (`mg/dL` ↔ `mmol/L`) updates the UI cleanly.
- **Tasks:** *(To be filled in `T02.16`.)*

---

## EP04 — Meal AI

- **Status:** open
- **Goal:** Deliver photo/text meal estimation via the HW5 BYO-key LLM adapter (`LlmClient` + `MealVisionAnalyzer` with Structured Output guardrails, deterministic `kcal` recomputation, zero glucose/PII transmission, and request cache) plus the editable meal draft composer screen (AI draft, barcode lookup, and manual edits).
- **Components touched:** `C03`, `C05`, `C06`, `C10`, `C11`
- **Acceptance scenario:** Install `:app-store` on the phone; store a BYO LLM API key in Android Keystore, submit a meal photo or description, receive an editable draft (never auto-saved, no dosing advice, `kcal` recomputed deterministically), adjust a component or portion scale, save it into the diary, and confirm it appears in history.
- **Tasks:** *(To be filled in `T02.16`.)*

---

## EP05 — Full Edition (Level B Analytics & Alerts)

- **Status:** open
- **Goal:** Ship `:app-full` alongside `:app-store` with `full`-only Level B capabilities in `:insights`: glycemic analytics (TIR/TBR/TAR/GMI and 24-hour AGP), app-computed 5-minute delta/trend, threshold alerts, and the "no glucose data" staleness alert (localized in `:app-full`), while `:app-store` remains strictly Level A.
- **Components touched:** `C02`, `C07`, `C10`, `C11`
- **Acceptance scenario:** Verify `T02.2` edition fitness check passes (`:app-store` has zero Level B/F dependencies or permissions); install `:app-full` on the phone, inspect TIR/TBR/TAR/GMI and AGP bands over stored glucose data, verify 5-minute delta/trend and chart target lines render, and trigger a threshold and no-data notification.
- **Tasks:** *(To be filled in `T02.16`.)*

---

## Later Epics (Coarse — Blocked on Research / Open Questions)

These vertical epics are intentionally coarse until their upstream research items ([docs/research/](research/)), spec open questions ([docs/spec.md Section 10](spec.md#10-open-questions-for-the-next-iteration)), and evidence audits (`T08.1`) are settled:

- **Direct CGM (`full` only):** Direct BLE/NFC sensor reading (`:cgm-direct`, FreeStyle Libre 2) wired into `:app-full` (`C08`, `C11`; blocked on `D48` BLE/NFC dependencies and `:data-f` spec).
- **Glucometer Calibration (`full` only):** Isolated `:data-f` storage and WLS glucometer calibration engine (`:calibration`) with lag and flat-trend handling (`C08`, `C11`; blocked on `spec 10` calibration thresholds and `T08.1`).
- **Physiological Model (`full` only):** Personal $K_{\text{carb}}$, rolling per-site ISF, 4-phase per-site insulin timings, IOB/COB, and 30-minute unexplained-rise detection (`:model`, `C04`, `C08`, `C11`; blocked on `T08.1`, `spec 10`, and `architecture 7.4`).
- **Forecast, What-if & Predictive Alerts (`full` only):** Versioned `GlucoseForecastEngine` with smooth inertia, non-dosing What-if simulator overlay, backtesting, and 20–30 min predictive hypoglycemia alerts (`:forecast`, `C09`, `C10`, `C11`; blocked on `spec 10.5`, `spec 10.7`, and physiological model).

---

## Pending Decisions
Undecided ideas and unapplied owner decisions live as `[idea]` and `[decided]` entries in [docs/journal.md](journal.md) (`grep "\[idea\]\|\[decided\]" docs/journal.md`).
