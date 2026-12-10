# ddiary — Project Journal (Decision Log & Inbox)

The journal is both the project log and the inbox.

**Rules:**
- One line per entry: `- Dnn YYYY-MM-DD [status] [tag] what, and the reason in a few words — link`. IDs are permanent and sequential.
- **Entries:** owner decisions (a choice between alternatives or a constraint for future work) and raw ideas/open questions not yet ready to be a task. Pure work goes straight to tasks, not here.
- **Status:**
  - `[idea]` — still thinking, not decided. An `[idea]` entry must **not** change `docs/spec.md`, `docs/architecture.md`, ADRs, `docs/epics.md`, or task scope; it may only produce a research item (`docs/research/`) or an open question (`docs/spec.md` Section 10, `docs/architecture.md` Section 7).
  - `[decided]` — the owner decided, not yet applied. **Only the owner sets `[decided]`**; agents may propose it in the hand-off but never set it (and an agent-proposed ADR stays `Proposed` until the owner accepts it). A `[decided]` entry is applied top-down — start at the highest level it affects (spec for requirements; ADR + architecture for system design), then epics, then tasks — and its status lists every home touched. A system-shaping entry is never turned directly into a task.
  - `[→ <home>]` — applied/triaged, listing every home touched (task IDs, spec/architecture/ADR/README/`AGENTS.md` sections, or commit hashes);
  - `[dropped]` — rejected, with the reason.
- **Inbox:** `grep "\[idea\]\|\[decided\]" docs/journal.md`. Before planning any task, the planner checks `[idea]` and `[decided]` entries with the task's tags; if one could change the task, it raises it with the owner instead of planning around it.
- Entries are never deleted and their meaning is never edited; only the status field changes. A later decision that changes an earlier one is a new entry `"supersedes Dmm"`, and the old entry gets `"(superseded by Dnn)"`.
- The journal never owns content: details live in the home it points to. Never restate numbers or requirements from the spec, ADRs, or epics.
- **Fixed tags:** `[process]` `[editions]` `[storage]` `[domain]` `[ingestion]` `[insulin]` `[meals-ai]` `[forecast]` `[alerts]` `[analytics]`. Add a new tag only with owner approval.
- **Archive rule:** When this file exceeds ~1000 lines, move closed months to `docs/journal/YYYY-MM.md` and keep `docs/journal.md` as the current month plus links to the archives; `[idea]` and `[decided]` entries always stay in `docs/journal.md`.

## 2026-12-08

- D1 2026-12-08 [→ README] [process] `ddiary` is a standalone app built from scratch, to keep a clean independent codebase — [README.md](../README.md)
- D2 2026-12-08 [→ README] [process] Primary audience is personal daily use by the owner, alongside coursework and portfolio goals — [README.md](../README.md)
- D3 2026-12-08 [→ ADR 0002, spec 9.6] [editions] Support a stripped `store` edition extractable to a separate repo, for safe store distribution — [ADR 0002](adr/0002-store-and-full-editions.md), [spec 9.6](spec.md#96-store-edition-autonomy)
- D4 2026-12-08 [→ AGENTS.md, spec 6.6] [forecast] Allow forecasting, live alerts, and What-if in `full` while prohibiting dosing recommendations, to balance personal utility and safety — [AGENTS.md](../AGENTS.md), [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only)
- D5 2026-12-08 [→ spec 2.1] [ingestion] Use Google Health Connect as a glucose source and primary `store` path, for store-compliant ingestion — [spec 2.1](spec.md#21-glucose-data-sources-mixed-levels-a-f)
- D6 2026-12-08 [→ ADR 0002] [editions] Enforce `store` vs. `full` via Gradle modules and an automated fitness check, to guarantee physical isolation — [ADR 0002](adr/0002-store-and-full-editions.md)
- D7 2026-12-08 [→ epics.md] [process] Defer MVP scoping until after architecture and epics are defined, to keep scope grounded — [docs/epics.md](epics.md)
- D8 2026-12-08 [→ spec 6.9] [analytics] Include TIR/TBR/GMI and AGP analytics, as core retrospective metrics — [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only)
- D9 2026-12-08 [→ ADR 0002] [editions] `store` ships Level A only while Level B and F stay `full`-only, to avoid EU MDR Class IIa exposure — [ADR 0002](adr/0002-store-and-full-editions.md), [Research 0002](research/0002-store-editions-mdr.md)
- D10 2026-12-08 [→ ADR 0003] [storage] Use SQLDelight 2.x for local persistence, for SQL-first time-series queries without KSP (no-data alert moved to D30) — [ADR 0003](adr/0003-storage.md), [Research 0001](research/0001-storage-sqldelight.md)
- D11 2026-12-08 [→ architecture 3.1, spec 0001] [domain] Use explicit core domain types (`GlucoseValue`, `EventTime`, `SourceId`, `InsulinUnits`), to prevent unit/timezone bugs — [architecture 3.1](architecture.md#31-core-domain-types-coredomain), [spec 0001](specs/0001-core-domain.md)
- D12 2026-12-08 [→ spec 2.2] [domain] Retain implausible glucose readings flagged instead of dropping them, for auditability without polluting charts (LO/HI display superseded by D26) — [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a)
- D13 2026-12-08 [→ ADR 0001] [meals-ai] Use a two-layer LLM boundary (`LlmClient` + `MealVisionAnalyzer`), to isolate providers and enforce guardrails — [ADR 0001](adr/0001-architecture-and-ai-boundary.md)
- D14 2026-12-08 [→ ADR 0002, architecture 2.3] [editions] Enforce edition dependency rules via a Gradle fitness check in CI/`check.js`, to catch boundary leaks automatically — [ADR 0002](adr/0002-store-and-full-editions.md), [architecture 2.3](architecture.md#23-edition-dependency-rule-and-fitness-check)
- D15 2026-12-08 [→ ADR 0003, architecture 4] [storage] Keep separate SQLite databases for Level A and Level F with stream-ready hygiene, so Level F data never leaks into `store` — [ADR 0003](adr/0003-storage.md), [architecture 4](architecture.md#4-storage-principles-sqldelight--sqlite)
- D16 2026-12-08 [→ architecture 3.3] [ingestion] Route `PullSource` and `PushSource` through a single write path in `:core:data`, for uniform validation and deduplication — [architecture 3.3](architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path)
- D17 2026-12-08 [→ architecture 5] [ingestion] Decouple ingestion from UI and live analysis via a reactive DB change stream, so consumers stay source-agnostic — [architecture 5](architecture.md#5-background-processing-and-data-flow)
- D18 2026-12-08 [→ epics.md] [process] Land principles-level architecture docs and ADRs before module scaffolding and numeric guardrail tuning, to avoid premature lock-in — [docs/epics.md](epics.md)
- D19 2026-12-08 [→ AGENTS.md] [process] Keep `AGENTS.md` concise with links to single-owner docs, to prevent rule duplication and drift — [AGENTS.md](../AGENTS.md)
- D20 2026-12-08 [→ ADR 0003] [storage] Give Level F storage its own `:data-f` module, to cleanly isolate Level F schemas from Level A — [ADR 0003](adr/0003-storage.md)

## 2026-12-09

- D21 2026-12-09 [→ README] [process] Align `README.md` roadmap with `docs/spec.md` and mark NL queries/RAG/MCP as TBD (tracked in D33), to avoid contradicting the privacy boundary — [README.md](../README.md)
- D22 2026-12-09 [→ spec 6.6, AGENTS.md] [forecast] Enforce hard non-dosing What-if limits, to keep the simulator strictly non-clinical — [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [AGENTS.md](../AGENTS.md)
- D23 2026-12-09 [→ ADR 0001] [editions] Put Level A Android adapters in dedicated platform modules and keep `:app-*` as thin composition roots, for clean edition boundaries — [ADR 0001](adr/0001-architecture-and-ai-boundary.md)
- D24 2026-12-09 [→ spec 3.1.3] [insulin] Classify automatic air-shot detection as Level A data hygiene, because it marks non-injected priming doses rather than interpreting therapy — [spec 3.1.3](spec.md#313-air-shot--priming-handling-level-a--data-hygiene)
- D25 2026-12-09 [→ docs/adr/] [process] Split architecture choices into three focused ADRs instead of one monolith, for clearer ownership — [docs/adr/](adr/)
- D26 2026-12-09 [→ spec 2.2] [domain] Show sensor `LO`/`HI` as distinct chart markers and hide only `IMPLAUSIBLE`, supersedes D12 on LO/HI — [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a)

## 2026-12-10

- D27 2026-12-10 [→ spec 6.6, spec 10] [forecast] Forecast curve has inertia (no sharp reversals), because real glucose cannot turn instantly — [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [Section 10](spec.md#10-open-questions-for-the-next-iteration)
- D28 2026-12-10 [→ spec 3.1.1, 5.2, 6.2, 6.4] [insulin] Injection site is recorded and the model estimates per site, because absorption differs by site and in lipodystrophy zones — [spec 3.1.1](spec.md#311-record-fields-level-a), [5.2](spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f), [6.2](spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only), [6.4](spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only)
- D29 2026-12-10 [→ spec 3.1.1] [insulin] NFC imports use an optional default site, to keep NFC scans frictionless — [spec 3.1.1](spec.md#311-record-fields-level-a)
- D30 2026-12-10 [→ spec 5.1, research 0002] [alerts] The no-data alert stays `full`-only until the store/MDR research allows it — [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [Research 0002](research/0002-store-editions-mdr.md)
- D31 2026-12-10 [idea] [process] Project facts live in the repo; decide whether process/session state goes to external agent memory (candidate: Basic Memory MCP; never health data, PII, or secrets) — [AGENTS.md](../AGENTS.md#workflow)
- D32 2026-12-10 [→ research/README, adr/README] [process] Research results live in `docs/research/` and ADRs link to them — [docs/research/README.md](research/README.md), [docs/adr/README.md](adr/README.md)
- D33 2026-12-10 [idea] [meals-ai] Natural-language queries / RAG / MCP over personal diary history require a separate privacy/architecture decision (on-device vs. explicit opt-in), blocked by Lethal Trifecta — [spec 7.4](spec.md#74-safety-privacy-and-resilience-level-a), [threat-model.md](security/threat-model.md)
- D34 2026-12-10 [idea] [forecast] Settle quantitative model, calibration, alert, and protocol thresholds before implementing dependent epics — [spec Section 10](spec.md#10-open-questions-for-the-next-iteration)
- D35 2026-12-10 [idea] [process] Settle deferred architecture choices (Level B build switch, IPC, backup coordination, LLM limits, shared Level A UI) — [architecture Section 7](architecture.md#7-open-questions)
- D36 2026-12-10 [idea] [meals-ai] Evaluate a "System 1" cheap LLM pre-check before the heavy meal model while keeping meal-history matching strictly on-device (Lethal Trifecta); needs its own ADR after HW5 — [threat-model.md](security/threat-model.md)
- D37 2026-12-10 [→ AGENTS.md] [process] PRs are merged with merge commits, never squash or rebase, so branch commit hashes stay in `main` — [AGENTS.md](../AGENTS.md#workflow)
- D38 2026-12-10 [→ README, AGENTS.md] [process] Establish top-down documentation hierarchy where higher levels win and contradictions are fixed in the higher level first, never worked around in code — [README.md](../README.md#documentation), [AGENTS.md](../AGENTS.md#workflow)
- D39 2026-12-10 [→ ADR 0004, T01.11, T01.12, T02.14, T10.1] [process] Before any UI work, review epics for cross-cutting foundations that must be in the skeleton first (localization, units, time zones, error handling, logging without health data, DI, theming/accessibility) — [docs/epics.md](epics.md), [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md)
- D40 2026-12-10 [idea] [process] Run periodic consistency audits of all documentation levels top-down, to catch and fix drift early — [README.md](../README.md#documentation)
- D41 2026-12-10 [→ docs/tasks/README.md] [process] Track one file per task under `docs/tasks/<epic>/` with status owned solely by the task file and task IDs in commit messages, so epics stay a clean map and history is git-traceable — [docs/tasks/README.md](tasks/README.md)
- D42 2026-12-10 [→ T02.12] [process] Enforce the `@Suppress` ban mechanically via Konsist over `.kt` files rather than detekt `ForbiddenAnnotation` (with `.gradle.kts` out of scope), because `@Suppress` can silence detekt itself — [T02.12](tasks/E02/T02.12-suppress-ban-and-task-files.md)
- D43 2026-12-10 [→ docs/specs/0001-core-domain.md, T01.10] [domain] Add `InsulinUnits` value type in `:core:domain`, to prevent raw float dose errors — [spec 0001](specs/0001-core-domain.md), [T01.10](tasks/E01/T01.10-add-insulin-units.md)
- D44 2026-12-10 [→ docs/epics.md] [process] Split UI/app delivery into E10 (Shared UI Foundations & Chart) and E11 (Android Apps, Widget, Watch Server & Direct CGM), so shared Level A UI foundations precede app wiring — [docs/epics.md](epics.md)
- D45 2026-12-10 [→ docs/tasks/README.md, docs/journal.md, AGENTS.md, .claude/skills/] [process] Adopt Definition of Ready (including owner dependency approval), `[idea]`/`[decided]` journal workflow, and conversation-outcome recording rule, so agents pick up only verified ready tasks and never apply undecided ideas — [docs/tasks/README.md](tasks/README.md), [AGENTS.md](../AGENTS.md)
- D46 2026-12-10 [→ AGENTS.md, docs/research/README.md, T08.1] [domain] Require an evidence level (`research` | `observation` | `hypothesis`) on every physiological or glucose-impact claim and prohibit hypotheses as default model parameters, to keep domain math grounded — [docs/research/README.md](research/README.md#evidence-levels-for-domain-claims), [T08.1](tasks/E08/T08.1-audit-spec-section-6-evidence-levels.md)
- D47 2026-12-10 [→ docs/epics.md, T01.11, T01.12, T02.14] [process] Place KMP cross-cutting foundations (`DisplayUnit`, `AppLocale`, `DomainError`, pure `Clock`/`IdGenerator` interfaces) in E01 and the raw-logging ban in E02, before UI/feature work — [docs/epics.md](epics.md), [T01.11](tasks/E01/T01.11-add-display-unit-locale-and-domain-error.md), [T01.12](tasks/E01/T01.12-add-clock-and-id-generator-ports.md), [T02.14](tasks/E02/T02.14-ban-raw-logging-in-main-sources.md)
- D48 2026-12-10 [idea] [process] Approve external KMP/Android dependencies per module before implementation (`kotlinx-coroutines-core` in `commonMain`, SQLDelight 2.x + `JdbcSqliteDriver`, Ktor client, `kotlinx-serialization`, Android Gradle Plugin / Compose / Material 3 / Glance, Health Connect SDK, AndroidX Security/NFC, embedded HTTP server, BLE/NFC CGM) — [AGENTS.md](../AGENTS.md#development--security-rules)
- D49 2026-12-10 [idea] [editions] Accept Proposed ADR 0004 for the shared Level A UI & localization module (`:ui-core`) — [ADR 0004](adr/0004-shared-level-a-ui-and-localization.md)
- D50 2026-12-10 [idea] [process] Decide approach for adapting the `pull-request` skill to the owner-pushes rule (unblocks `T02.9`) — [T02.9](tasks/E02/T02.9-adapt-pull-request-skill.md)
