# ddiary — Decision Log

Concise index of owner decisions (D1–D26). Where an ADR, spec section, or `AGENTS.md` rule owns the details, this log points to it rather than duplicating content.

## 2026-12-08

- **D1 (2026-12-08):** `ddiary` is a standalone app built from scratch.
- **D2 (2026-12-08):** Primary audience is personal daily use by the owner, alongside coursework and portfolio goals.
- **D3 (2026-12-08):** Support a stripped `store` edition extractable to a separate repository — see [ADR 0002](adr/0002-store-and-full-editions.md) and [spec 9.6](spec.md#96-store-edition-autonomy).
- **D4 (2026-12-08):** Allow forecasting, live alerts, and What-if in `full` while prohibiting automated dosing and dose recommendations — see [AGENTS.md](../AGENTS.md) and [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only).
- **D5 (2026-12-08):** Add Google Health Connect (`BloodGlucoseRecord`) as a glucose source and primary `store` ingestion path — see [spec 2.1](spec.md#21-glucose-data-sources-mixed-levels-a-f).
- **D6 (2026-12-08):** Enforce `store` vs. `full` boundaries via Gradle modules and an automated dependency-graph fitness check — see [ADR 0002](adr/0002-store-and-full-editions.md).
- **D7 (2026-12-08):** Defer MVP scoping until after architecture and epics are defined — see [docs/epics.md](epics.md).
- **D8 (2026-12-08):** Include TIR/TBR/GMI and AGP analytics — see [spec 6.9](spec.md#69-mandatory-glycemic-analytics-tir--tbr--gmi-and-agp-level-b-full-only).
- **D9 (2026-12-08):** `store` ships Level A only; Level B (behind a build-time switch) and Level F ship in `full` only — see [ADR 0002](adr/0002-store-and-full-editions.md) and [Research 0002](research/0002-store-editions-mdr.md).
- **D10 (2026-12-08):** Use SQLDelight 2.x for local persistence (with a Kotlin 2.3.0 compatibility spike before implementation) — see [ADR 0003](adr/0003-storage.md) and [Research 0001](research/0001-storage-sqldelight.md). *(Follow-up item tracked alongside D10: "no glucose data for N minutes" alert added in [spec 5.1](spec.md#51-global-units-target-range-and-language-mixed-levels-a-b) and [spec 9.2](spec.md#92-level-b--full-only-keep-a-build-time-switch-for-level-b-for-future-flexibility--never-a-runtime-flag).)*
- **D11 (2026-12-08):** Core domain types (`GlucoseValue`, `EventTime`, `SourceId`, `InsulinUnits`, client UUID) — see [docs/architecture.md 3.1](architecture.md#31-core-domain-types-coredomain) and [docs/specs/0001-core-domain.md](specs/0001-core-domain.md).
- **D12 (2026-12-08):** Retain out-of-range glucose readings (`< 30` or `> 500` mg/dL) flagged `IMPLAUSIBLE` and exclude them from chart, analytics, and forecast (Level A filter; `LO`/`HI` display corrected in D26) — see [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a).
- **D13 (2026-12-08):** Two-layer LLM boundary (`LlmClient` + `MealVisionAnalyzer`) in `:meal-ai` with Ktor adapters, guardrails, and deterministic `kcal` — see [ADR 0001](adr/0001-architecture-and-ai-boundary.md).
- **D14 (2026-12-08):** Enforce edition level dependency rules via a Gradle fitness check in `./gradlew check` and `scripts/check.js`, and fix `gradlew.bat` invocation on Windows — see [ADR 0002](adr/0002-store-and-full-editions.md) and [docs/architecture.md 2.3](architecture.md#23-edition-dependency-rule-and-fitness-check).
- **D15 (2026-12-08):** Separate SQLite databases for Level A (`:core:data`) and Level F (`:data-f`), stream-ready columns, UTC offset in seconds, `(source, external_id)` dedup, soft delete, and no persisted derived meal totals — see [ADR 0003](adr/0003-storage.md) and [docs/architecture.md 4](architecture.md#4-storage-principles-sqldelight--sqlite).
- **D16 (2026-12-08):** `PullSource` and `PushSource` interfaces feeding a single write path in `:core:data` — see [docs/architecture.md 3.3](architecture.md#33-data-sources-pullsource--pushsource-and-single-write-path).
- **D17 (2026-12-08):** Background processing split: Level A ingestion scheduler writes to DB, reactive DB change stream drives UI and (`full`-only) live analysis — see [docs/architecture.md 5](architecture.md#5-background-processing-and-data-flow).
- **D18 (2026-12-08):** Sequence architecture docs, ADRs, and `scripts/check.js` fixes ahead of module scaffolding, fitness checks, and LLM guardrail numeric limits.
- **D19 (2026-12-08):** Keep `AGENTS.md` concise and link to single-owner docs instead of duplicating content — see [AGENTS.md](../AGENTS.md).
- **D20 (2026-12-08):** Dedicated Level F module `:data-f` owns the Level F database — see [ADR 0003](adr/0003-storage.md).

## 2026-12-09

- **D21 (2026-12-09):** Align `README.md` roadmap weeks 3–5 with `docs/spec.md` and mark NL queries/RAG/MCP as TBD — see [README.md](../README.md) and [docs/epics.md](epics.md#pending-decisions).
- **D22 (2026-12-09):** Hard What-if limits (slider starts at 0, no "best" dose highlight, simulated band only, never copied to diary) — see [spec 6.6](spec.md#66-forecast-curve-and-what-if-mode-insulin-injection-simulator-level-f-full-only) and [AGENTS.md](../AGENTS.md).
- **D23 (2026-12-09):** Isolate Level A Android adapters (NFC pen, widget, watch server, Keystore) in dedicated Level A platform modules; keep `:app-*` as thin composition roots — see [ADR 0001](adr/0001-architecture-and-ai-boundary.md).
- **D24 (2026-12-09):** Automatic air-shot detection is Level A data hygiene — see [spec 3.1.3](spec.md#313-air-shot--priming-handling-level-a--data-hygiene).
- **D25 (2026-12-09):** Maintain three focused ADRs (AI boundary/layering, editions, storage) instead of one combined ADR — see [docs/adr/](adr/).
- **D26 (2026-12-09):** Display sensor `LO`/`HI` as distinct markers on the chart; hide only `IMPLAUSIBLE` (corrects D12) — see [spec 2.2](spec.md#22-storage-plausibility-and-refresh-frequency-level-a).
