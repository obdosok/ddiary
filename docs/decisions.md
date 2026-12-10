# ddiary — Decision Log

**Rules:**
- Every entry is one line: what was decided, the reason in a few words, and a link to where the details live. Never restate numbers or requirements that live in the spec, an ADR, or epics. `docs/decisions.md` alone owns only decisions with no other home (process, priorities) and reversals of earlier decisions.
- Every entry starts with one tag from the fixed list: `[process]` `[editions]` `[storage]` `[domain]` `[ingestion]` `[insulin]` `[meals-ai]` `[forecast]` `[alerts]` `[analytics]`. Add a new tag only with owner approval.
- When this file exceeds ~1000 lines, move closed months to `docs/decisions/YYYY-MM.md` and keep `docs/decisions.md` as the current month plus links to the archives.

## 2026-12-08

- [process] **D1 (2026-12-08):** `ddiary` is a standalone app built from scratch, to keep a clean independent codebase.
- [process] **D2 (2026-12-08):** Primary audience is personal daily use by the owner, alongside coursework and portfolio goals.
- [editions] **D3 (2026-12-08):** Support a stripped `store` edition extractable to a separate repo, for safe store distribution — [ADR 0002](adr/0002-store-and-full-editions.md), [spec 9.6](spec.md#96-store-edition-autonomy).
- [forecast] **D4 (2026-12-08):** Allow forecasting, live alerts, and What-if in `full` while prohibiting dosing recommendations, to balance personal utility and safety — [AGENTS.md](../AGENTS.md), [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only).
- [ingestion] **D5 (2026-12-08):** Use Google Health Connect as a glucose source and primary `store` path, for store-compliant ingestion — [spec 2.1](spec.md#21-glucose-data-sources-mixed-levels-a-f).
- [editions] **D6 (2026-12-08):** Enforce `store` vs. `full` via Gradle modules and an automated fitness check, to guarantee physical isolation — [ADR 0002](adr/0002-store-and-full-editions.md).
- [process] **D7 (2026-12-08):** Defer MVP scoping until after architecture and epics are defined, to keep scope grounded — [docs/epics.md](epics.md).
- [analytics] **D8 (2026-12-08):** Include TIR/TBR/GMI and AGP analytics, as core retrospective metrics — [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only).
- [editions] **D9 (2026-12-08):** `store` ships Level A only while Level B and F stay `full`-only, to avoid EU MDR Class IIa exposure — [ADR 0002](adr/0002-store-and-full-editions.md), [Research 0002](research/0002-store-editions-mdr.md).
- [storage] **D10 (2026-12-08):** Use SQLDelight 2.x for local persistence, for SQL-first time-series queries without KSP — [ADR 0003](adr/0003-storage.md), [Research 0001](research/0001-storage-sqldelight.md) (no-data alert moved to [D30](#2026-12-10)).
- [domain] **D11 (2026-12-08):** Use explicit core domain types (`GlucoseValue`, `EventTime`, `SourceId`, `InsulinUnits`), to prevent unit/timezone bugs — [architecture 3.1](architecture.md#31-core-domain-types-coredomain), [spec 0001](specs/0001-core-domain.md).
- [domain] **D12 (2026-12-08):** Retain implausible glucose readings flagged instead of dropping them, for auditability without polluting charts (LO/HI display revised in D26) — [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a).
- [meals-ai] **D13 (2026-12-08):** Use a two-layer LLM boundary (`LlmClient` + `MealVisionAnalyzer`), to isolate providers and enforce guardrails — [ADR 0001](adr/0001-architecture-and-ai-boundary.md).
- [editions] **D14 (2026-12-08):** Enforce edition dependency rules via a Gradle fitness check in CI/`check.js`, to catch boundary leaks automatically — [ADR 0002](adr/0002-store-and-full-editions.md), [architecture 2.3](architecture.md#23-edition-dependency-rule-and-fitness-check).
- [storage] **D15 (2026-12-08):** Keep separate SQLite databases for Level A and Level F with stream-ready hygiene, so Level F data never leaks into `store` — [ADR 0003](adr/0003-storage.md), [architecture 4](architecture.md#4-storage-principles-sqldelight--sqlite).
- [ingestion] **D16 (2026-12-08):** Route `PullSource` and `PushSource` through a single write path in `:core:data`, for uniform validation and deduplication — [architecture 3.3](architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path).
- [ingestion] **D17 (2026-12-08):** Decouple ingestion from UI and live analysis via a reactive DB change stream, so consumers stay source-agnostic — [architecture 5](architecture.md#5-background-processing-and-data-flow).
- [process] **D18 (2026-12-08):** Land principles-level architecture docs and ADRs before module scaffolding and numeric guardrail tuning, to avoid premature lock-in.
- [process] **D19 (2026-12-08):** Keep `AGENTS.md` concise with links to single-owner docs, to prevent rule duplication and drift — [AGENTS.md](../AGENTS.md).
- [storage] **D20 (2026-12-08):** Give Level F storage its own `:data-f` module, to cleanly isolate Level F schemas from Level A — [ADR 0003](adr/0003-storage.md).

## 2026-12-09

- [process] **D21 (2026-12-09):** Align `README.md` roadmap with `docs/spec.md` and mark NL queries/RAG/MCP as TBD, to avoid contradicting the privacy boundary — [README.md](../README.md), [epics Pending Decisions](epics.md#pending-decisions).
- [forecast] **D22 (2026-12-09):** Enforce hard non-dosing What-if limits, to keep the simulator strictly non-clinical — [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [AGENTS.md](../AGENTS.md).
- [editions] **D23 (2026-12-09):** Put Level A Android adapters in dedicated platform modules and keep `:app-*` as thin composition roots, for clean edition boundaries — [ADR 0001](adr/0001-architecture-and-ai-boundary.md).
- [insulin] **D24 (2026-12-09):** Classify automatic air-shot detection as Level A data hygiene, because it marks non-injected priming doses rather than interpreting therapy — [spec 3.1.3](spec.md#313-air-shot--priming-handling-level-a--data-hygiene).
- [process] **D25 (2026-12-09):** Split architecture choices into three focused ADRs instead of one monolith, for clearer ownership — [docs/adr/](adr/).
- [domain] **D26 (2026-12-09):** Show sensor `LO`/`HI` as distinct chart markers and hide only `IMPLAUSIBLE`, reversing their accidental exclusion in D12 — [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a).

## 2026-12-10

- [forecast] **D27 (2026-12-10):** Forecast curve has inertia (no sharp reversals), because real glucose cannot turn instantly — [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only), [Section 10](spec.md#10-open-questions-for-the-next-iteration).
- [insulin] **D28 (2026-12-10):** Injection site is recorded and the model estimates per site, because absorption differs by site and in lipodystrophy zones — [spec 3.1.1](spec.md#311-record-fields-level-a), [5.2](spec.md#52-insulin-catalog-and-basal-schedule-mixed-levels-a-f), [6.2](spec.md#62-automatic-personal-insulin-timing-estimation-level-f-full-only), [6.4](spec.md#64-isf-insulin-sensitivity-factor-level-f-full-only).
- [insulin] **D29 (2026-12-10):** NFC imports use an optional default site, to keep NFC scans frictionless — [spec 3.1.1](spec.md#311-record-fields-level-a).
- [alerts] **D30 (2026-12-10):** The no-data alert stays `full`-only until the store/MDR research allows it — [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b), [Research 0002](research/0002-store-editions-mdr.md).
- [process] **D31 (2026-12-10):** Project facts live in the repo; process/session state may go to external agent memory (pending) — [epics Pending Decisions](epics.md#pending-decisions).
- [process] **D32 (2026-12-10):** Research results live in `docs/research/` and ADRs link to them — [docs/research/README.md](research/README.md), [docs/adr/README.md](adr/README.md).
