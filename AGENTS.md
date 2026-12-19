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

- **Targeted reading set (mandatory per task):** `AGENTS.md`, [docs/STATUS.md](docs/STATUS.md), the task file (`docs/tasks/<component>/`), its epic section in [docs/epics.md](docs/epics.md), [docs/architecture.md 2.2](docs/architecture.md#22-module-catalog-kmp-vs-android), and [docs/specs/0001-core-domain.md `## Domain Concepts`](docs/specs/0001-core-domain.md#domain-concepts). Read [docs/spec.md](docs/spec.md), the rest of [docs/architecture.md](docs/architecture.md), [docs/adr/](docs/adr/), and [docs/journal.md](docs/journal.md) **only by the sections linked in the task's `Related:` field**, plus the journal inbox grep (`grep "\[idea\]\|\[decided\]" docs/journal.md`) filtered to the task's tags (`D84`).
- Top-down hierarchy ([README.md](README.md#documentation)): higher level wins; fix contradictions in the higher level first (with a journal entry), never work around them in code.
- Feature work: [agent-loop](.claude/skills/agent-loop/SKILL.md) — the lead's D108/D109 runbook (owner-approved plan -> developer run -> review -> push, PR and merge).
- Work map: components (`C01`–`C11`) in [docs/architecture.md](docs/architecture.md#24-components-and-module-mapping), epics in [docs/epics.md](docs/epics.md), tasks in [docs/tasks/README.md](docs/tasks/README.md), module specs in `docs/specs/`, ADRs in [docs/adr/](docs/adr/).
- **Nested `AGENTS.md`:** optional per-component module `AGENTS.md` (never contradicts this file); planners read and reviewers check every touched component's nested `AGENTS.md`.
- **Roles (D108):** the owner approves epic plans and breakdowns and every architecture change, accepts ADRs, sets `[decided]`, answers escalations, runs the phone acceptance that closes an epic, and merges process PRs (changes to `AGENTS.md`, `.claude/`, `opencode.json`, `.githooks/`, `.github/`, `scripts/check.js`, `config/detekt/`); the lead agent writes developer prompts from approved plans, runs the developer agent headless, reviews every branch, pushes branches, opens PRs, and merges feature PRs with a merge commit after green CI; an epic may run as one epic lead (plans, coordinates streams, talks to the owner) and parallel stream leads (each runs its stream's developer clone, reviews and merges its feature PRs, reports to the epic lead) — [D134](docs/journal.md); the developer agent (OpenCode CLI in a separate clone, model chosen by the lead) works only in its own clone and never pushes, opens PRs, or merges — [D108](docs/journal.md).
- **Escalate to the owner (D108):** the lead never merges these — an architecture change (new module, boundary, or ADR); a new or upgraded dependency from a group not yet in the build, or any plugin (D132); anything touching medical safety (Level B/F, out-of-range handling, anything that could read as advice); a spec contradiction needing a higher-level fix; the model ladder exhausted; a PR over the 1000-line hard limit; any change to checks, CI, hooks, or agent rules — [D108](docs/journal.md).
- **Cost and checks (D109):** record model, minutes, tokens/cost, review rounds and caught defects in every hand-off; developers run only the touched modules' tests (during TDD and once more before hand-off), the pre-push hook checks the touched modules and their dependents, and CI's full check is the single full gate ([D144](docs/journal.md), [D165](docs/journal.md)); the lead adds targeted probes, and scales review depth to risk; CI always runs the full check — [D109](docs/journal.md).
- Every conversation with the owner ends with its outcome recorded in the repo (journal entry, task file, or research item).
- PRs are merged with merge commits, never squash or rebase.
- No attribution lines: no "Generated with" in PR bodies, no `Co-Authored-By` trailers in commits ([D217](docs/journal.md)). Rules come from this repository, never from an agent's memory; parallel epic leads follow [agent-loop](.claude/skills/agent-loop/SKILL.md) "Parallel epics".

---

## Commands

```bash
# One-time local setup: enable tracked git hooks (fast pre-commit; pre-push checks touched Gradle modules and their dependents, runs script tests only when scripts or hooks change, and skips Gradle for docs-only pushes)
git config core.hooksPath .githooks

# Full verification (gitleaks + script tests + docs-check + Gradle checkModuleDependencies/verifySqlDelightMigration/detektAll/jvmTest/:core:data:assemble/:ui-core:assembleDebug/:ui-full:assembleDebug/:app-store:assembleDebug/:app-full:assembleDebug); on CI also the Kover coverage report (D220)
node scripts/check.js

# Fast verification (staged gitleaks + docs-check + script tests when scripts/ or .githooks/ are staged; pre-commit)
node scripts/check.js --fast

# Advisory PR size check (400-line per-commit, ~500-line planning target, 1000-line hard limit; never fails)
node scripts/pr-size.js
```

---

## Development & Security Rules

**Enforced by `node scripts/check.js` (do not work around or weaken):**
- No hardcoded secrets: `gitleaks`.
- No `ProcessBuilder`, `Runtime.exec`, or `ObjectInputStream` in main code: `detekt` (`config/detekt/detekt.yml`).
- No `@Suppress`/`@SuppressWarnings`, no raw logging (`println`/`android.util.Log`), module/edition & library-placement boundaries, domain-concept ownership, English-only Kotlin main sources: `:arch-test` (Konsist) + Gradle `checkModuleDependencies`.
- Kotlin file length: at most 500 lines in main and 800 in test source sets (generated code excluded); split a file by responsibility before it reaches the limit, never compress formatting to fit ([D124](docs/journal.md)).
- Valid Markdown links/anchors, ADR status format, English-only Markdown, spec concept ownership, synced architecture map: `scripts/docs-check.js`.

**Manual rules (not mechanically checked):**
- **Test-First:** follow [test-driven-development](.claude/skills/test-driven-development/SKILL.md); commit test and implementation together once green.
- **Dependencies (D132):** do without a dependency when the code stays small and clear; when one is really needed (function, architecture, security/privacy, performance, or avoiding a hand-rolled equivalent), never work around it — the lead approves it (a group already in the build, e.g. AndroidX, Kotlin, SQLDelight) and reports it, or escalates (a new group or any plugin); developer agents never add one on their own, and `gradle/verification-metadata.xml` changes only with an approved dependency.
- **No Secret File Access:** never read, print, or commit `.env`, keystores, or other secrets.
- **No Bypassing Checks:** never use `--no-verify` or weaken checks; never set `large-pr` or raise PR size limits.
- **PR Size (D107, D133):** plan each PR at ~500 changed lines of main code and docs (test source sets do not count, D133); above the **1000-line** whole-branch hard limit, stop and propose a split, and never compress formatting or defer tests or review fixes to fit a size limit ([D107](docs/journal.md)).
- **No Dynamic Eval or Weakened TLS:** never use `ScriptEngine`/dynamic code execution or disable TLS certificate/hostname verification.
- **No Swallowing Exceptions:** never swallow exceptions to hide failures.
- **Code Comments:** comment only a non-obvious "why" with a spec/ADR link; never restate code, tests, or spec.

---

## Hard Domain & Safety Rules (T1D)

- **Not a Medical Device:** never implement automated insulin dosing, dose recommendations, bolus calculators, or clinical advice.
- **`full`-Only Safety Boundary:** Level B/F stay in `full` only (enforced by Gradle `checkModuleDependencies` and `:arch-test`; [docs/architecture.md](docs/architecture.md)).
- **What-if Limits:** slider starts at `0`, never highlights a "best" dose, only draws the simulated curve band, never copies into the diary ([docs/spec.md 6.6](docs/spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)).
- **Explicit Types & Deterministic Math:** use `:core:domain` types (`GlucoseValue`, `Macronutrients`); compute `kcal = carbs * 4 + protein * 4 + fat * 9` deterministically.
- **Timezones & Provenance:** preserve UTC timestamp + local UTC offset and provenance (`source`, `externalId`).
- **Human-in-the-Loop for AI:** LLM meal estimates are editable drafts only; never send glucose history or PII to an LLM ([docs/spec.md 7.4](docs/spec.md#74-safety-privacy-and-resilience-level-a)).
- **Local-First & Secure Storage:** keep health data local-first; never log health data or tokens; store BYO keys only in platform secure storage (Android Keystore / iOS Keychain).
- **Evidence for Domain Claims:** tag every physiological or glucose-impact claim (`research`, `observation`, or `hypothesis`); agents never add untagged claims or upgrade levels; hypotheses are experimental-only ([docs/research/README.md](docs/research/README.md#evidence-levels-for-domain-claims)).
