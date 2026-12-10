# AGENTS.md — ddiary

Guidance and hard rules for AI agents and contributors working on **ddiary** (T1D diary, analytics, and modeling).

**Editions:** `store` (Level A only: ingestion, storage, display, manual logging — zero glucose/dose interpretation) and `full` (Levels A + B + F).

**Documentation Index** *(single owner per fact — link instead of duplicating)*:
- [README.md](README.md) — product overview, medical disclaimer, and roadmap
- [docs/spec.md](docs/spec.md) — functional specification and edition levels (A / B / F)
- [docs/architecture.md](docs/architecture.md) — Gradle modules, ports, dependency rules, and storage
- [docs/adr/](docs/adr/) — architectural decision records ([ADR 0001](docs/adr/0001-architecture-and-ai-boundary.md), [ADR 0002](docs/adr/0002-store-and-full-editions.md), [ADR 0003](docs/adr/0003-storage.md))
- [docs/security/threat-model.md](docs/security/threat-model.md) — LLM threat model, trust boundaries, and Lethal Trifecta

---

## Global Instructions

1. **Think Before Coding:** State assumptions explicitly; surface ambiguities and trade-offs before guessing; never invent requirements, clinical formulas, or unrequested infrastructure.
2. **Simplicity First:** Write the minimum clear code for the current requirement; only add interfaces where [docs/architecture.md](docs/architecture.md) calls for them.
3. **Surgical Changes:** Touch only files and lines directly relevant to the task; match existing style; do not refactor unrelated code.
4. **Goal-Driven Execution:** Define verifiable success criteria before implementing; prefer fast deterministic checks; make at most **3 fix attempts** per failing check, then stop and report what fails and why.

---

## Workflow

A new session reads [docs/STATUS.md](docs/STATUS.md), then [docs/epics.md](docs/epics.md).
Owner decisions and open ideas are logged in [docs/journal.md](docs/journal.md) as one-line pointers; details live in the spec, ADRs, or epics.
Documentation hierarchy ([README.md](README.md#documentation)): the higher level wins; changes flow top-down; a contradiction found lower down is fixed in the higher level first (with a [docs/journal.md](docs/journal.md) entry), never worked around in code.
Feature work runs via the [agent-loop](.claude/skills/agent-loop/SKILL.md) skill (`planning` -> `development` -> `review` -> owner hand-off).
Permanent architectural components (`C01`–`C11`) live in [docs/architecture.md](docs/architecture.md#24-components-and-module-mapping), vertical feature epics (`EP01`–`EP05`+) and delivery order live in [docs/epics.md](docs/epics.md), individual tasks and their status live in `docs/tasks/<component>/` ([docs/tasks/README.md](docs/tasks/README.md)), module specs in `docs/specs/`, and architectural decisions in [docs/adr/](docs/adr/).
**Nested `AGENTS.md` convention:** a component may optionally add a module-folder `AGENTS.md` (e.g. `core/data/AGENTS.md`) for component-specific checks, test approach, or review checklists; it must never contradict this root `AGENTS.md`. Planners read and reviewers check the nested `AGENTS.md` of every component a task touches.
The owner approves plans (and epic task breakdowns) before development starts and performs all pushes/PRs.
Every conversation with the owner ends with its outcome recorded in the repo — a journal entry, a task file, or a research item; nothing stays only in chat.
PRs are merged with merge commits, never squash or rebase, so branch commit hashes stay in `main`.

---

## Commands

```bash
# One-time local setup: enable tracked git hooks (fast pre-commit, full pre-push)
git config core.hooksPath .githooks

# Full verification (gitleaks + hook/script tests + docs check + detekt + all JVM tests incl. Konsist)
# Runs on pre-push and CI; agents run it before review and before owner hand-off (never use --no-verify)
node scripts/check.js

# Fast verification (staged gitleaks + docs check + script tests when scripts/ or .githooks/ are staged)
# Runs automatically on pre-commit
node scripts/check.js --fast

# Advisory PR size check (warns above 400 lines vs origin/main; never fails)
node scripts/pr-size.js
```

---

## Development & Security Rules

- **Test-First Workflow:** Build features and bug fixes test-first with the `test-driven-development` skill: confirm the new test fails before implementing; commit test and implementation together once green.
- **No Unapproved Dependencies:** Never add or upgrade dependencies, plugins, or `gradle/verification-metadata.xml` without explicit human approval in the task.
- **No Secret Access:** Never read, print, or commit `.env`, keystores, or other secrets.
- **No Hardcoded Secrets:** Never hardcode API keys, tokens, or credentials anywhere in code, tests, or docs.
- **No Bypassing Checks:** Never bypass hooks (`--no-verify`), weaken/disable checks, or add `@Suppress` for detekt rules to make checks pass.
- **No Shell Execution or Untrusted Deserialization:** Never use `ProcessBuilder`/`Runtime.exec` or Java deserialization (`ObjectInputStream`) of untrusted data in main code.
- **No Dynamic Eval or Weakened TLS:** Never use script/eval engines (`ScriptEngine`, dynamic code execution) and never disable TLS certificate or hostname verification.
- **No PR Size Overrides:** Never set the `large-pr` label or raise the PR size limit.
- **No Swallowing Exceptions:** Never swallow exceptions to hide failures.
- **English-Only Artifacts:** Write all commits, PRs, code comments, identifiers, and docs in English (except UI localization tables).
- **Code Comments:** Comment only a non-obvious "why" with a link to the spec or ADR; never restate the code, tests, or spec.

---

## Hard Domain & Safety Rules (T1D)

- **Not a Medical Device:** Never implement automated insulin dosing, dose recommendations, bolus calculators, or clinical advice.
- **`full`-Only Safety Boundary:** Level B and F modules live exclusively in `full`; `:app-store` and Level A modules must never depend on B or F ([docs/architecture.md](docs/architecture.md)).
- **What-if Limits:** Slider starts at `0`, never highlights a "best" dose, only draws the simulated curve band, and never copies into the diary ([docs/spec.md 6.6](docs/spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- **Explicit Types & Deterministic Math:** Use `:core:domain` types (e.g., `GlucoseValue`, `Macronutrients`); compute `kcal = carbs * 4 + protein * 4 + fat * 9` deterministically.
- **Timezones & Provenance:** Always preserve UTC timestamp + local UTC offset and provenance (`source`, `externalId`).
- **Human-in-the-Loop for AI:** LLM meal estimates are editable drafts only; never send glucose history or PII to an LLM ([docs/spec.md 7.4](docs/spec.md#74-safety-privacy-and-resilience-level-a)).
- **Local-First & Secure Storage:** Keep health data local-first; never log health data or tokens; store BYO keys only in platform secure storage (Android Keystore / iOS Keychain).
- **Evidence for Domain Claims:** Every physiological or glucose-impact claim in specs, ADRs, or domain journal entries must carry an evidence level (`research`, `observation`, or `hypothesis`); agents never add an untagged claim or upgrade a level, and hypotheses are experimental-only ([docs/research/README.md](docs/research/README.md#evidence-levels-for-domain-claims)).
