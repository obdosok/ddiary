# AGENTS.md — ddiary

Guidance and hard rules for AI agents and contributors working on **ddiary**, a personal Type 1 Diabetes (T1D) diary, analytics, and modeling application.

**Editions:** `ddiary` ships as two Gradle-separated editions — `store` (**Level A** only: ingestion, storage, display, and manual logging with zero interpretation of glucose or insulin dose data) and `full` (**Levels A + B + F**: adds analytics, modeling, forecasting, direct CGM, and calibration).

**Documentation Index** *(every fact has one owner — link instead of duplicating)*:
- [README.md](README.md) — product overview, medical disclaimer, and 5-week roadmap
- [docs/spec.md](docs/spec.md) — functional specification and edition levels (A / B / F)
- [docs/architecture.md](docs/architecture.md) — Gradle modules, ports, dependency rules, and storage principles
- [docs/adr/](docs/adr/) — architectural decision records ([ADR 0001](docs/adr/0001-architecture-and-ai-boundary.md), [ADR 0002](docs/adr/0002-store-and-full-editions.md), [ADR 0003](docs/adr/0003-storage.md))

---

## Global Instructions

1. **Think Before Coding:** State assumptions explicitly; surface ambiguities and trade-offs before guessing; push back when a simpler approach works; never invent product requirements, clinical formulas, or unrequested infrastructure.
2. **Simplicity First:** Write the minimum clear code that solves the current requirement; avoid speculative abstractions and only add interfaces where [docs/architecture.md](docs/architecture.md) calls for them.
3. **Surgical Changes:** Touch only files and lines directly relevant to the task; match existing style; do not refactor unrelated code; clean up only unused code introduced by your own edits.
4. **Goal-Driven Execution:** Define verifiable success criteria before implementing; prefer fast deterministic checks (KMP JVM unit tests, schema/parsing tests); iterate until all checks pass.

---

## Commands

Run deterministic checks before committing or opening a pull request:

```bash
# Unified project verification (hook tests + KMP JVM tests)
node scripts/check.js
./scripts/check.sh

# Antigravity destructive-command hook tests only
node --test .agents/hooks/check-destructive-command.test.js

# Shared KMP JVM tests and full Gradle check (Unix / Git Bash)
./gradlew :shared:jvmTest --no-daemon
./gradlew check --no-daemon
```

```powershell
# Shared KMP JVM tests (Windows PowerShell)
.\gradlew.bat :shared:jvmTest --no-daemon
```

> **JDK note:** `scripts/check.js` automatically detects `JAVA_HOME`, `java` on `PATH`, or Android Studio's bundled JBR.

---

## Hard Domain & Safety Rules (T1D)

- **Not a Medical Device:** Never implement automated insulin dosing, dose recommendations, bolus calculators, or clinical advice.
- **`full`-Only Safety Boundary:** Analytics (Level B) and modeling, forecasting, What-if simulation, IOB/COB, alerts, calibration, direct CGM, ISF, and personal timings (Level F) live exclusively in `full` modules; `:app-store` and all Level A modules must never depend on B or F (an automated Gradle fitness check will be enforced once the modules exist — see [docs/architecture.md](docs/architecture.md)).
- **What-if Limits:** The What-if slider always starts at `0`, never highlights or selects a "best" dose, only draws the simulated curve band, and never copies its value into the diary (see [docs/spec.md Section 6.6](docs/spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- **Explicit Types & Deterministic Math:** Use explicit domain types in `:core:domain` (e.g., `GlucoseValue`, `Macronutrients`) — never raw ambiguous floats; compute meal calories deterministically (`kcal = carbs * 4 + protein * 4 + fat * 9`).
- **Timezones & Provenance:** Always preserve UTC timestamp + local UTC offset and data provenance (`source`, `externalId`); see [docs/architecture.md](docs/architecture.md).
- **Human-in-the-Loop for AI:** LLM meal estimates are always editable drafts for user confirmation; never transmit glucose history or PII to an LLM.
- **Privacy & Secrets:** Keep health data local-first; never log sensitive health data, API keys, or tokens; store BYO API keys and credentials exclusively in platform secure storage (Android Keystore / iOS Keychain) and never commit `.env` files or secrets.

---

## Testing & Maintenance

- **English-Only Repository Artifacts:** All git commit messages, PRs, code comments, identifiers, and documentation must be written in English (except application UI localization tables).
- Cover domain logic, validation, deduplication, analytics, and model math with fast JVM unit tests in the KMP modules (`:core:domain`, `:core:data`, `:diary`, `:meal-ai`, `:insights`, `:model`, `:forecast`, `:calibration`).
- Keep documentation consistent with single ownership per fact as modules evolve.
