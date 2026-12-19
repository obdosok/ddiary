# ADR 0007: Layered Adapters and Per-Entity Entry Services

## Status

Accepted (2026-12-11)

## Based on research

none

## Context

As `ddiary` moves from early foundation modules (`:core:domain`, `:meal-ai`, `:meal-ai:openai-compat`) into `EP01`–`EP04` (`:core:data`, `:diary`, `:ingest:*`, `:platform:*`, `:ui-core`), five structural tensions have surfaced across the current design:

1. **Duplicate write paths and scattered data hygiene:** The current architecture places the single write path (`IngestionWritePipeline`) in `:core:data` while placing manual logging use-cases (`LogGlucoseUseCase`, `LogInsulinUseCase`, `LogMealUseCase`), NFC import (`ImportNfcInsulinUseCase`), and air-shot detection (`AirShotDetector`) in `:diary`. Without one per-entity entry service, manual UI inputs and automatic sources risk diverging on validation or data hygiene.
2. **Database coupling in `:diary`:** `:diary` currently depends on `:core:data` (`:diary -> :core:data`), coupling use-cases to the SQLDelight storage module rather than to repository ports.
3. **Protocol vs. domain boundaries in source adapters:** Device and source adapters should know only their wire/OS protocol and emit source-neutral entity inputs without cross-entity coupling, while avoiding speculative generic BLE/NFC transport modules before two protocols actually share them.
4. **Generic LLM mechanics mixed with meal logic:** `:meal-ai` currently holds both generic LLM transport/safety mechanics (`LlmClient`, `Llm*`, `LlmTransportException`, `DosingAdviceGuardrail`) and meal-specific prompts, schemas, nutrition tools, and meal-domain types (`NaturalUnit`, `MealDraftComponent`, `MealDraft`, `FoodDefaultsSource`). Extracting generic LLM mechanics keeps `DosingAdviceGuardrail` app-wide for any future LLM consumer while keeping `:meal-ai` focused on meals.
5. **Technical utilities mixed into `:core:domain`:** `:core:domain` currently mixes T1D domain concepts (`GlucoseValue`, `Macronutrients`, `InsulinUnits`) with technical cross-cutting types (`ApiKey`, `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator`, `AppLocale`).

This ADR supersedes the `:meal-ai` ownership of `LlmClient` in [ADR 0001](0001-architecture-and-ai-boundary.md) and [ADR 0006](0006-openai-compat-llm-adapter.md) (once accepted) and refines the single-write-path boundary in [ADR 0003](0003-storage.md) and [ADR 0005](0005-local-companion-loopback-ingestion.md).

## Decision

### 1. Per-Entity Entry Services in `:diary` (Single Write Path)

Every Level A diary entity has **one entry service (use-case)** in `:diary` that **all** inputs go through — manual UI entry and automatic sources alike:

- `GlucoseEntryService` *(proposed name)* — validates input, applies glucose plausibility classification (`classifyGlucosePlausibility` from `:core:domain`, flagging `OK | IMPLAUSIBLE | LO | HI`), and writes via `GlucoseRepository`.
  - *Amendment (2026-12-12, owner-approved):* the statuses also include `OUT_OF_RANGE`, for a manual reading outside the plausible range, written only after explicit confirmation ([journal D87](../journal.md), [spec 2.2](../spec.md#22-storage-plausibility-and-refresh-frequency-level-a)).
- `InsulinEntryService` *(proposed name)* — validates input, applies Level A data hygiene (automatic air-shot marking, optional default `InjectionSite` for NFC imports), and writes via `InsulinRepository`.
  - *Amendment (2026-12-19, owner-approved):* the NFC pen import lives in `PenScanImporter` in `:diary`, next to `InsulinEntryService`; both apply the same insulin write rules and write via `InsulinRepository` (the pen import in one `importBatch` transaction), so insulin keeps one write path ([journal D213](../journal.md), [ADR 0010](0010-nfc-smart-pen-reading.md)).
- `MealEntryService` *(proposed name)* — validates input, computes deterministic `kcal = carbs * 4 + protein * 4 + fat * 9` via `:core:domain`, and writes via `MealRepository`. `MealEntryInput` supports both composite meals (`>= 1` `MealComponent`, used by manual UI entry and AI drafts) and imported meals from `:ingest:local-events` with `0` components when `carbs_g` is omitted (never fabricating `0 g`; [spec 3.2](../spec.md#32-meals-level-a)).

Manual UI flows and automatic source adapters produce the **same** source-neutral input object for that entity and call the **same** entry service. Nothing writes to Level A SQLite tables by another route. (Level F raw sensor values and calibration points write strictly to the separate `:data-f` Level F database per [ADR 0003](0003-storage.md), while calibrated Level F glucose readings route through `GlucoseEntryService` in `:diary`.)

### 2. Invert `:diary -> :core:data` (Repository Ports in `:diary`)

- **Repository ports and reactive change-stream ports live in `:diary`:** `GlucoseRepository`, `InsulinRepository`, `MealRepository`, `SettingsRepository`, and change-stream contracts are declared in `:diary`.
- **Consumers depend on `:diary`, never on `:core:data`:** `:platform:widget`, `:platform:watch-server`, `:insights`, `:model`, and `:calibration` depend on `:diary` (ports and change streams), **not** on `:core:data`. Only `:core:data` itself and the composition roots (`:app-store`, `:app-full`) depend on `:core:data`.
- **`:core:data`** is the SQLDelight persistence adapter implementing `:diary`'s repository ports, owning schema/migrations, transactional `(source, external_id)` deduplication, revision-aware upserts (`higher source_revision wins`), soft deletes, and reactive change-stream emission on committed writes.
- **Dependency direction inverted:** `:diary` depends on `:core:domain` and `:core:common` (**not** `:core:data`). `:core:data` depends on `:diary`, `:core:domain`, and `:core:common`.

**Trade-off evaluation & recommendation:**
- *Pros:* `:diary` use-cases and entry services are physically decoupled from SQLDelight/SQLite (fast in-memory fake-repository JVM tests); `:ui-core -> :diary` cannot even transitively see `:core:data`; the single-write-path invariant is enforced by module structure.
- *Cons:* `:core:data` depends on `:diary` (port signature changes recompile `:core:data`), and tests maintain lightweight in-memory fakes alongside SQLDelight `JdbcSqliteDriver` adapter tests.
- *Recommendation:* **Invert now.** Neither `:core:data` nor `:diary` is scaffolded yet (`EP01`), so the code migration cost is zero and the boundary stays clean from day one.

### 3. Protocol-Only Device and Source Adapters

- Each single-entity device or source adapter knows **only** its wire/OS protocol and emits source-neutral input objects for one entity:
  - `:platform:nfc-pen` decodes the smart-pen NFC protocol and emits insulin dose inputs (zero knowledge of meals or glucose).
  - `:ingest:xdrip`, `:ingest:nightscout`, and `:cgm-direct` (Level F, `full` only) decode their protocols and emit glucose readings (zero knowledge of insulin or meals).
- Composition roots (`:app-store`, `:app-full`) wire adapter streams/batches into `:diary` entry services (and in `full`, `:cgm-direct` -> `:calibration` -> `:data-f` / `GlucoseEntryService`).
- **No speculative transport modules:** Generic BLE or NFC connection handling is split from protocol decoding only when two real protocols actually share it.
- **Multi-entity sources and `:diary` ingestion router:** Two `docs/spec.md` sources span multiple entities over one protocol/SDK: `:ingest:local-events` (glucose, insulin, and meals over one loopback HTTP cursor journal, [spec 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [ADR 0005](0005-local-companion-loopback-ingestion.md)) and `:ingest:healthconnect` (glucose and physical activity, [spec 2.1](../spec.md#21-glucose-data-sources-mixed-levels-a-f), [spec 3.5](../spec.md#35-physical-activity-level-a)). Multi-entity adapters emit typed per-entity events; a small router in `:diary` dispatches them to the per-entity entry services (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService`). Composition roots (`:app-store`, `:app-full`) only wire adapters to the router/entry services and never contain dispatch logic.

### 4. Generic LLM Module (`:llm`) vs. Meal Adapter (`:meal-ai`)

Split the current `:meal-ai` stack into two cleanly separated Level A KMP layers:

- **`:llm` *(proposed module name, Component `C05`, depends only on `:core:common`)*:**
  - Owns `LlmClient` port and all `Llm*` transport types (`LlmImage`, `LlmMessage`, `LlmToolDefinition`, `LlmToolCall`, `LlmResponseSchema`, `LlmFinishReason`, `LlmUsage`, `LlmRequest`, `LlmResponse`, `LlmStreamEvent`), `LlmTransportException`.
  - Owns structured-output enforcement against a caller-supplied JSON Schema, bounded validation retries, per-operation call budget, timeouts/retries, untrusted-data wrapping, and an **app-wide mandatory output policy hook** where `DosingAdviceGuardrail` applies to **every** LLM output. *(Implementation note: per owner decision in [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md), validation retries, call budget, and the tool loop stay in `MealVisionAnalyzer` until a second LLM consumer exists.)*
  - Knows **nothing** about food, meals, glucose, or insulin (enforced at the Gradle level: `:llm` does not depend on `:core:domain`).
  - Concrete transport adapter **`:llm:openai-compat`** *(planned rename of `:meal-ai:openai-compat` in [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md); allowed dependencies: `:llm` and `:core:common` only)* implements `LlmClient`. Until `T05.10` runs, `:meal-ai:openai-compat` keeps its current path.
- **`:meal-ai` *(Component `C05`, depends on `:llm`, `:core:domain`, `:core:common`)*:**
  - Becomes the meal adapter: `MealVisionAnalyzer`, `MealPrompts`, `MealDraftSchema`, `MealToolSchemas`, `MealToolRegistry`/`RegisteredTool`/`ToolExecutionResult`, `MealAnalysisInput`/`MealAnalysisResult`/`MealAiError`/`MealAnalysisEvent`/`MealAnalysisMetadata`, `MealConfidence`, `MealAnalysisCache` port, and `BarcodeFoodLookup`.
    - *Amendment (2026-12-18, owner-approved):* the barcode lookup port `BarcodeFoodLookup` lives in `:diary` and its adapter in `:food:openfoodfacts`, not in `:meal-ai` ([journal D176](../journal.md)).
  - Maps validated LLM output into `:core:domain` meal types (`MealDraft` / `MealComponent`), after which the user-confirmed draft enters `MealEntryService` via the same path as manual entry.

### 5. T1D Domain (`:core:domain`) vs. Technical Shared Kernel (`:core:common`)

- **`:core:domain` (`C01`, depends only on `:core:common`)** holds **only** T1D domain concepts, organized by subdomain packages:
  - `com.ddiary.domain.glucose`: `GlucoseValue`, `GlucoseSourceFlag`, `RawGlucoseReading`, `GlucosePlausibilityStatus`, `classifyGlucosePlausibility` (pure function applied by `GlucoseEntryService`), `DisplayUnit`.
  - `com.ddiary.domain.insulin`: `InsulinUnits`, `InjectionSite`, pure air-shot detection rules (applied by `InsulinEntryService`).
  - `com.ddiary.domain.meal`: `Macronutrients`, `NaturalUnit`, `MealComponent`, `MealDraft` (editable draft shared by manual entry and AI), `FoodDefaultItem`, `PortionConversion`, portion conversion/scaling math, `FoodDefaultsSource` port.
  - `com.ddiary.domain` (root): `DomainError` (shared typed domain/port failures).
  - `com.ddiary.domain.time` / provenance: `EventTime`, `SourceId`, `PullSource`, `PushSource`.
  - *Amendment (2026-12-12, owner-approved):* `EventTime`, `SourceId`, `PullSource`, and `PushSource` live in the root package `com.ddiary.domain`, not in `com.ddiary.domain.time`, because subpackages must not import each other ([journal D85](../journal.md)).
- **`:core:common` *(proposed module name, Component `C01`, `Allowed deps: none`)*:** holds technical cross-cutting types and ports with zero T1D semantics:
  - `ApiKey` (generalized as a redacted secret value, also used for Nightscout tokens), `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator`, `AppLocale` (user setting consumed by UI and LLM language selection).

**Evaluation & recommendation (`:core:common` module vs. packages + Konsist rule):**
- *Option A — Separate `:core:common` module (Recommended):* Gives compile-time Gradle isolation so `:llm` and `:platform:keystore` cannot even see `GlucoseValue`, `InsulinUnits`, or `Macronutrients`. This physically reinforces the privacy boundary (`docs/security/threat-model.md`) at the cost of one tiny KMP module.
- *Option B — `com.ddiary.domain.common` package inside `:core:domain` + Konsist rule:* Avoids adding a Gradle module, but leaves `:llm` and `:platform:keystore` depending on `:core:domain` at compile time, relying solely on Konsist tests to catch T1D type leaks.
- *Recommendation:* Adopt **`:core:common`**; the compile-time privacy isolation for `:llm` and `:platform:keystore` outweighs the minimal Gradle boilerplate of one small KMP module.

### 6. Target Placement of Current `:meal-ai` and `:core:domain` Types

Upon acceptance of this ADR, the `## Domain Concepts` registry in [docs/specs/0001-core-domain.md](../specs/0001-core-domain.md) updates as follows:

| Type / Concept | Target module & package | Target owning task |
| :--- | :--- | :--- |
| `ApiKey`, `AppLocale` | `:core:common` (`com.ddiary.common`) | [T01.13](../tasks/C01/T01.13-extract-core-common-module.md) |
| `SecureSecretStore`, `Clock`, `LocalOffsetResolver`, `IdGenerator` | `:core:common` (`com.ddiary.common`) | `T01.7` (`SecureSecretStore`), `T01.12` (`Clock`, `LocalOffsetResolver`, `IdGenerator`) |
| `NaturalUnit`, `MealComponent` (replaces `MealDraftComponent`), `MealDraft` | `:core:domain` (`com.ddiary.domain.meal`) | `T01.6` (and `T05.9` removes `:meal-ai` copies) |
| `FoodDefaultsSource`, `FoodDefaultItem`, `PortionConversion` | `:core:domain` (`com.ddiary.domain.meal`) | `T03.12` (and `T05.9` / `T03.12` migrates `:meal-ai`) |
| `LlmClient`, `Llm*`, `LlmTransportException`, `DosingAdviceGuardrail` | `:llm` (`com.ddiary.llm`) | [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) |
| OpenAI-compat transport adapter (`:llm:openai-compat`, renamed from `:meal-ai:openai-compat`) | `:llm:openai-compat` (`com.ddiary.llm.openaicompat`) | [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md) |
| `MealVisionAnalyzer`, `MealPrompts`, `MealDraftSchema`, `MealToolSchemas`, `MealToolRegistry`, `RegisteredTool`, `ToolExecutionResult`, `MealAnalysisInput`/`Result`/`Event`/`Metadata`, `MealAiError`, `MealConfidence` | `:meal-ai` (`com.ddiary.mealai`) | Existing (`T05.5`) / `T05.9` |

## Consequences

### Positive
- One canonical write path per diary entity (`GlucoseEntryService`, `InsulinEntryService`, `MealEntryService`) eliminates drift between manual entry and automatic ingestion.
- `:diary` and `:ui-core` have zero Gradle dependency (direct or transitive) on SQLDelight or `:core:data`.
- `:llm` has zero Gradle dependency on `:core:domain`, guaranteeing at compile time that generic LLM transport/guardrail code cannot access T1D domain models, while `DosingAdviceGuardrail` protects every LLM call app-wide.
- Single-entity device/source adapters stay minimal, testable, and free of cross-entity coupling.

### Negative
- Adds two small Level A KMP modules (`:core:common`, `:llm`) and requires a follow-up refactoring commit to move existing `:meal-ai` and `:core:domain` types once accepted.
- `:core:data` depends on `:diary` for diary repository ports (requiring port changes in `:diary` to be implemented in `:core:data`).
- Requires reconciling `docs/spec.md` Sections 7 and 9.5 (which currently mention `LlmClient` under `:meal-ai` and omit `:llm` / `:core:common`), and clarifying how multi-entity sources (`:ingest:local-events`, `:ingest:healthconnect`) dispatch to per-entity entry services.

## Rejected Alternatives

- **Keep `IngestionWritePipeline` in `:core:data` and `:diary -> :core:data`:** Leaves data hygiene split between `:core:data` (glucose plausibility) and `:diary` (air-shot detection, deterministic meal kcal) and couples use-cases to the storage module.
- **Keep `LlmClient` and `DosingAdviceGuardrail` in `:meal-ai`:** Forces any future non-meal LLM feature to depend on meal prompts/schemas or duplicate the dosing-advice guardrail and retry/budget machinery.
- **Keep technical utilities (`ApiKey`, `SecureSecretStore`, `Clock`, `IdGenerator`, `AppLocale`) in `:core:domain` with only a Konsist rule:** Leaves `:llm` and `:platform:keystore` depending on `:core:domain` at compile time instead of enforcing domain isolation at the Gradle boundary.
- **Create speculative `:transport:ble` / `:transport:nfc` modules upfront:** Adds unnecessary indirection before two real protocols share transport code.
