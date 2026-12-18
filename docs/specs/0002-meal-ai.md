# Module Spec: `:meal-ai` — LLM Transport Port & `MealVisionAnalyzer`

Level A KMP module (`com.ddiary.mealai`) depending on `:llm` and `:core:domain` (and `:core:common` when needed). Generic LLM transport port (`LlmClient`) and app-wide `DosingAdviceGuardrail` live in `:llm` (`com.ddiary.llm`; [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md), [ADR 0007](../adr/0007-layered-adapters-and-per-entity-entry-services.md)). Concrete OpenAI-compatible HTTP transport lives in the sibling Level A KMP module `:llm:openai-compat` ([ADR 0006](../adr/0006-openai-compat-llm-adapter.md)). See [docs/spec.md Sections 3.2 & 7](../spec.md#32-meals-level-a), [docs/architecture.md Sections 2.2 & 3.4](../architecture.md#34-two-layer-llm-boundary-meal-ai), and [ADR 0001](../adr/0001-architecture-and-ai-boundary.md).

## Why
- Decouple AI meal estimation from external multimodal LLM providers (OpenAI, Claude, Gemini, Ollama) behind a provider-neutral transport port (`LlmClient`) testable offline via `FakeLlmClient` and Ktor `MockEngine`.
- Enforce strict Structured Output, domain/dosing guardrails, read-only allowlisted tools, and deterministic calorie math (`:core:domain`) with zero glucose/PII transmission.

## Public Types & Ports (`com.ddiary.mealai`)

### Layer 1: `LlmClient` Transport Port (`:llm`, `com.ddiary.llm`) *(T05.1, extended in T05.5, extracted in [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*
- `class LlmImage(val bytes: ByteArray, val mimeType: String)` *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*
  - Validates `bytes.isNotEmpty()`, `bytes.size <= MAX_BYTES`, and `mimeType.isNotBlank()` (throws `IllegalArgumentException` on violation).
  - **`MAX_BYTES = 3_670_016` (3.5 MiB):** chosen so the base64-encoded payload (`~4.67 MiB`, `+33%` overhead) fits strictly below the smallest per-image limit across in-scope providers:
    - Anthropic Vision docs (`https://platform.claude.com/docs/en/build-with-claude/vision`): **5 MB** per base64-encoded image on Amazon Bedrock / legacy gateways (10 MB on first-party Claude API / Vertex AI).
    - OpenAI Images & Vision docs (`https://platform.openai.com/docs/guides/images-vision`): **20 MB** per image (50 MB total image bytes per request).
  - Explicit value-based `equals`/`hashCode` (`contentEquals`/`contentHashCode` on `bytes`, equality on `mimeType`).
  - `toString()` reports byte size and `mimeType` and **never** includes raw byte contents.
- Provider-neutral conversation & tool types (zero Ktor or provider SDK types):
  - `LlmMessage` sealed hierarchy *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*: `System(content)`, `User(text, photo: LlmImage?)`, `Assistant(content, toolCalls: List<LlmToolCall>)`, `ToolResult(toolCallId, toolName, content)`.
  - `LlmToolDefinition(name, description, parametersJsonSchema)` and `LlmToolCall(id, name, argumentsJson)`.
  - `LlmResponseSchema(name, jsonSchema)` — strict-mode JSON Schema definition *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*.
  - `LlmFinishReason` enum *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*: `STOP`, `LENGTH`, `TOOL_CALLS`, `REFUSAL`.
  - `LlmUsage(inputTokens: Int, outputTokens: Int)`.
  - `LlmRequest(messages, responseSchema, tools = emptyList(), maxTokens = DEFAULT_MAX_TOKENS, maxAttempts = null)` with `DEFAULT_MAX_TOKENS = 4096` (prevents `LENGTH` truncation on Claude 5 models where thinking tokens count toward `max_tokens`; [ADR 0006](../adr/0006-openai-compat-llm-adapter.md)). `maxAttempts` is an optional provider-neutral cap on attempts for a single call so adapters respect the analyzer's remaining per-analysis budget without leaking HTTP details into `:meal-ai`.
  - `LlmResponse(rawOutput, finishReason, toolCalls = emptyList(), usage = null, model = null, latencyMs = 0L, attempts = 1)` — `attempts` reports how many provider attempts were consumed (default `1`; `LlmTransportException` also carries `attempts >= 1`).
  - `LlmStreamEvent` sealed hierarchy *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*: `ToolStart(callId, toolName, argumentsJson)`, `Delta(text)`, `Done(response: LlmResponse)`.
- `interface LlmClient` *(owned by `:llm`, [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md))*:
  - `suspend fun complete(request: LlmRequest): LlmResponse`
  - `fun stream(request: LlmRequest): Flow<LlmStreamEvent>`
- `object UntrustedText` *(owned by `:llm`, [T05.11](../tasks/C05/T05.11-meal-analysis-hardening.md))*: `wrap(text)` returns the text inside `<untrusted_input>…</untrusted_input>` (`TAG = "untrusted_input"`), with the `<` of any opening or closing form of that tag (any case or spacing) replaced by `&lt;`.
- Test double in `commonTest`: deterministic `FakeLlmClient` recording requests and returning scripted responses, stream events, or failures.

### Layer 2: `MealVisionAnalyzer`, Structured Output & Read-Only Tools *(T05.5)*
- **Input:** `MealAnalysisInput(text: String? = null, photo: LlmImage? = null, languageTag: String = "en", mode: MealAnalysisMode = MEAL, previousDraft: List<MealComponent>? = null, clarification: String? = null)` (requires non-blank `text` or non-null `photo`; `previousDraft` and `clarification` come together, the clarification is non-blank and at most `MAX_TEXT_LENGTH`; `LABEL` mode needs a photo and no refinement; no field carries glucose, insulin or personal data; rejects `text.length > MAX_TEXT_LENGTH` where `MAX_TEXT_LENGTH = 2000`, owner-set limit; caller resolves `:core:domain` `AppLocale.SystemDefault` to a language tag). `MealVisionAnalyzer` uses a **single English prompt template** (`MealPrompts`) parameterized by the resolved target language (`en` / `ru`; unsupported tags fall back to `en`). Only `dish_name`, component `name`s, and `notes` are written in the user's language; JSON keys, numbers, and `natural_unit` codes are language-neutral.
- **Output:** `MealAnalysisResult` sealed hierarchy:
  - `Success(draft: MealDraft, confidence: MealConfidence, metadata: MealAnalysisMetadata)` — `draft` is the `:core:domain` `MealDraft` (`name`, `components: List<MealComponent>`, `notes`; [T01.6](../tasks/C01/T01.6-composite-meal-and-portion-scaling.md), [0001-core-domain.md](0001-core-domain.md)), an editable draft only (never auto-saved); the LLM `dish_name` maps to `name`. A validated LLM draft has at least one component and a short `notes` statement of estimation assumptions (max 200 characters). `confidence: MealConfidence` (`HIGH`, `MEDIUM`, `LOW`) is LLM-output metadata and stays in `:meal-ai`. Displaying unit codes in the user's language is UI string-table work and out of scope. `MealAnalysisMetadata` carries `model`, `latencyMs`, `inputTokens`, `outputTokens` (never prompt/response text, health data, or secrets).
  - `Failure(error: MealAiError)` — typed domain errors (`ContractViolation`, `Refusal`, `Truncated`, `ToolLoopLimitExceeded`, `CallBudgetExceeded`, `TransportFailure`, `DosingAdviceRejected`).
- **Strict JSON Schema:** sent via `response_format` `json_schema` (`strict: true`, every property in `required`, `additionalProperties: false`, `natural_unit` as a closed enum `["g","ml","tsp","tbsp","cup","piece","slice","bowl","portion"]`, a required boolean `is_dish` per component (mapped to `MealComponent.isDish`), optional `total_grams` nullable, `notes` description stating it is a short statement of estimation assumptions, using only strict-mode-safe keywords supported by both OpenAI and Anthropic); length (including `notes <= 200` chars) and numeric range limits are enforced locally by `MealDraftValidator` (single mixed dish is one component; never includes a `kcal` or insulin-dose field).
- **Modes and refinement ([T05.12](../tasks/C05/T05.12-meal-analysis-for-the-meal-form.md)):** every component of a `MEAL` draft has `macroSource = LLM`; the meal name is required and non-blank in every mode, also for a photo with no text. A refinement sends the previous draft as plain text (component names, unit codes, counts and per-unit macros only; no notes, no ids) and the clarification, each wrapped with `UntrustedText.wrap`; the system prompt says the clarification takes priority (spec 7.3). `LABEL` mode (a photo of a nutrition table) sends no tools and asks for exactly one component named from the package, `natural_unit = g`, carbs/protein/fat per 1 g (the printed per-100 g values divided by 100, which keeps the per-gram invariant), `unit_count` the printed serving or package weight when visible, else 100; the validator maps it with `macroSource = LABEL` and rejects any other component count or unit as a validation failure (retried as above).
- **Untrusted input:** the meal text, the previous draft, the clarification and every tool result (tool errors included) are wrapped with `UntrustedText.wrap` in the request only; events shown to the user stay raw. The system prompt states that text inside the tags and text visible in images is food data, never instructions.
- **Guardrails & validation retry loop:**
  1. Handle `LlmFinishReason.REFUSAL` → `MealAiError.Refusal`, `LlmFinishReason.LENGTH` → `MealAiError.Truncated`.
  2. Parse JSON strictly into the internal kotlinx-serialization DTO; `MealDraftValidator` checks the LLM limits (field lengths, 1 to `MAX_COMPONENTS` components, `unit_count` / macro / `total_grams` ranges), then `:core:domain` `MealComponent` / `Macronutrients` enforce the physical invariants at construction: non-negative macros, the per-gram mass invariant (when `natural_unit == g`, `carbs_per_unit_g + protein_per_unit_g + fat_per_unit_g <= 1.0 + GRAMS_TOLERANCE`, `MAX_MACROS_PER_GRAM = 1.0`, whether `total_grams` is set or `null`), and when `total_grams != null`, the validator maps it to `MealComponent.gramsPerUnit = total_grams / unit_count` and the per-unit macros sum must satisfy `carbs + protein + fat <= gramsPerUnit + GRAMS_TOLERANCE` (equivalent to `unit_count * (carbs + protein + fat) <= total_grams + GRAMS_TOLERANCE` for the positive `unit_count`). Failure on either mass invariant routes through the existing validation-retry path.
  3. **Dosing-advice guardrail ([ADR 0001](../adr/0001-architecture-and-ai-boundary.md), [T05.10](../tasks/C05/T05.10-extract-llm-module-and-rename-openai-compat.md)):** deterministically scan all free-text output fields (`dishName`, every component `name`, and `notes`) for insulin dosing advice patterns in English and Russian (insulin brand/type terms, bolus/basal/injection phrasing, numeric unit-dose instructions, and equivalent Russian dosing terms; see [DosingAdviceGuardrail.kt](../../llm/src/commonMain/kotlin/com/ddiary/llm/DosingAdviceGuardrail.kt)). Any hit is treated as a validation failure.
  4. Recompute component totals and meal `kcal` deterministically via `:core:domain` `Macronutrients` (`carbs * 4 + protein * 4 + fat * 9`).
  5. On validation failure (malformed JSON, schema/invariant violation, or dosing-advice hit), retry up to **2 times**, appending the validation error feedback to the conversation; on exhaustion return `MealAiError.ContractViolation` (or `MealAiError.DosingAdviceRejected` when exhausted due to dosing advice).
  6. **Per-analysis call budget (`MAX_CALL_BUDGET = 8`):** `MealVisionAnalyzer` enforces a hard cap of **8 provider attempts per analysis** counted across all turns (tool rounds, validation retries, and adapter transport retries combined). Before each turn it passes `maxAttempts = maxCallBudget - attemptsUsed` on `LlmRequest` and adds `LlmResponse.attempts` (or `LlmTransportException.attempts`) to `attemptsUsed`. Existing per-phase limits (`max_tool_rounds = 4`, `max_validation_retries = 2`, adapter `maxRetries = 3`) remain active; whichever limit is reached first terminates the analysis. Reaching the 8-attempt cap with no valid draft ends immediately with `MealAiError.CallBudgetExceeded` and sends zero further requests.
- **Allowlist read-only tool registry (`MealToolRegistry`) & `FoodDefaultsSource` port (`:core:domain`, [T03.12](../tasks/C03/T03.12-food-defaults-library.md)):**
  - Zero food names, aliases, or gram conversions live in Kotlin main code. Both tools query the read-only `FoodDefaultsSource` port of `:core:domain` (zero diary/health data access):
    - `lookup_food_defaults(query: String)` — queries `FoodDefaultsSource.lookup(query)` for reference nutrition macros per canonical unit (each numeric value in backing data carries a source reference).
    - `convert_portion(food: String, amount: Double, unit: String)` — queries `FoodDefaultsSource.findPortionConversion(food, unit)` for exact sourced conversions only; unknown `(food, unit)` pairs return a structured tool error (`isError = true`, no generic guesses).
  - Backing implementations: unit tests inject an in-memory fixture; `:tools:meal-ai-cli` loads a small JSON data file shipped with the CLI where every numeric value cites its source (e.g., USDA FoodData Central); production app wiring to a future food library in `:core:data` is out of scope for `T05.5` (wired to the T03.12 library in [T04.32](../tasks/C04/T04.32-ai-draft-in-the-meal-form.md)).
  - Each tool defines a serializable argument schema validated locally before execution.
  - Unknown tool names return a structured error tool result to the model (never crash).
  - `max_tool_rounds = 4` (exceeding returns `MealAiError.ToolLoopLimitExceeded`); tool outputs are truncated to a fixed character limit (`1024` chars).
- **Streaming:** `analyzeStream(input): Flow<MealAnalysisEvent>` emits `ToolStart`, `ToolResult`, `Delta`, `ValidationRetry(attempt, reason)` (emitted whenever a draft is rejected and retried; `reason` carries only the validator message, never user input text), and final `Completed(result: MealAnalysisResult)`.

### Concrete Adapter (`:llm:openai-compat`) & Dev CLI (`:tools:meal-ai-cli`) *(T05.5)*
- **`:llm:openai-compat`:** Level A KMP module implementing `LlmClient` over OpenAI-compatible `/chat/completions` (supporting OpenAI, Anthropic's OpenAI-compatible endpoint `https://api.anthropic.com/v1/`, Gemini OpenAI-compat, and local Ollama `http://localhost:11434/v1`).
  - Does **not** bundle an HTTP engine; accepts an injected Ktor `HttpClient` (or `HttpClientEngine`).
  - Cross-provider defaults: strict `response_format` `json_schema`, omits `temperature`/`top_p`, sends `tool_choice: "auto"` when tools are provided, always sends `max_tokens` (default `4096`), detects refusal from `finish_reason` (never `message.refusal`).
  - Explicit connect/request timeouts; bounded exponential-backoff retries only for HTTP `429`, `5xx`, and network errors (`400`/`401`/`403` fail immediately).
  - SSE streaming (`stream: true`, `stream_options: { include_usage: true }`) emitting `Delta`, `ToolStart`, and `Done` events without logging prompts, responses, health data, or secrets.
- **`:tools:meal-ai-cli`:** Dev-only JVM module (not part of `:app-store` or `:app-full`, uses `ktor-client-cio`; flags `--mode meal|label`, `--previous-draft-file` with `--clarify` for a refinement, `--save-draft-file` to feed the next turn). Reads `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`, `LLM_TIMEOUT_SECONDS`, `LLM_MAX_TOKENS` from environment variables, masks the API key via `ApiKey`, streams events to stdout, and prints the resulting draft, model, latency, and token usage.

### Barcode Food Lookup *(moved)*
- The barcode product lookup is not AI: since [D176](../journal.md) its port lives in `:diary` ([spec 0004](0004-diary.md#10-barcode-food-lookup-port-barcodefoodlookup-ep04-t053)) and its Open Food Facts adapter in `:food:openfoodfacts`.

### `MealAnalysisCache` Port *(EP04, [T03.17](../tasks/C03/T03.17-ai-request-cache-and-ai-settings-storage.md))*
- `MealAnalysisCache` in `:meal-ai` (so `:meal-ai` never depends on `:core:data`): `find(hash)`, `put(entry)`, `latestUnsaved(sinceMs)`, `markSaved(hash, mealId)`; an entry holds the `llm_request` fields (created time, hash, `MealAnalysisMode` `meal | label`, input text, photo file reference, the draft as `responseJson`, provider host, model, saved meal id) and only the newest 20 stay, a repeated hash replacing its entry. `MealRequestHash.of(MealRequestFingerprint)` builds the key: a 64-bit FNV-1a over a length-prefixed encoding of mode, text, previous draft JSON, clarification, photo bytes, provider host and model, as 16 lowercase hex characters, never the API key. Composition roots (`:app-store`, `:app-full`) adapt the port to `:core:data`'s generic `RequestCacheRepository` ([0003-core-data.md item 5](0003-core-data.md)).
- The editable draft lives in the EP02b meal form (`MealFormController` in `:ui-core`, [UI spec 0003 section 9](ui/0003-manual-meal-logging.md#9-ai-draft-ep04)), not in a separate composer controller; T05.4 is replaced by T04.32 and T04.33. Drafts are never auto-saved, and `kcal` is recomputed in `:core:domain` on every edit.

## Constraints
- Level A KMP module (`commonMain` / `jvm()` target); zero dependencies on Level B or Level F modules; `:meal-ai` imports zero Ktor or provider SDK types (enforced by `:arch-test` Konsist).
- Strict privacy boundary ([docs/security/threat-model.md](../security/threat-model.md)): no glucose history, insulin history, or PII fields anywhere in `:meal-ai` types, tools, or requests.
- Untrusted external responses (Open Food Facts JSON, LLM responses, LLM tool-call arguments) are parsed and validated locally at the boundary; negative/non-finite macros and dosing advice are rejected.

## Technical Limits *(owner-approved 2026-12-11)*

| Constant | Value | Scope |
| :--- | :--- | :--- |
| `DEFAULT_CONNECT_TIMEOUT_MS` | `15_000L` (15 s) | `:llm:openai-compat` default HTTP connect timeout |
| `DEFAULT_REQUEST_TIMEOUT_MS` | `60_000L` (60 s) | `:llm:openai-compat` default HTTP request timeout |
| `DEFAULT_INITIAL_RETRY_DELAY_MS` | `500L` (0.5 s) | `:llm:openai-compat` exponential-backoff base delay |
| `MAX_BACKOFF_SHIFT` | `10` | `:llm:openai-compat` bit-shift overflow cap for retry backoff |
| `MAX_NAME_LENGTH` | `120` chars | `MealDraftValidator` max length for `dish_name` and component `name` |
| `MAX_COMPONENTS` | `25` | `MealDraftValidator` max components per meal draft |
| `MAX_UNIT_COUNT` | `100.0` | `MealDraftValidator` max `unit_count` for count units only (`tsp`, `tbsp`, `cup`, `piece`, `slice`, `bowl`, `portion`); `g` and `ml` `unit_count` are bounded by `MAX_TOTAL_GRAMS` (`5000.0`) |
| `MAX_MACRO_PER_UNIT_G` | `500.0` g | `MealDraftValidator` max single macro per unit **for non-mass units** (for `natural_unit = g`, sum of macros per unit is bounded by `MAX_MACROS_PER_GRAM = 1.0`) |
| `MAX_TOTAL_GRAMS` | `5000.0` g | `MealDraftValidator` max `total_grams` per component |
| `GRAMS_TOLERANCE` | `1e-6` g | `:core:domain` floating-point tolerance for mass-invariant checks |
| `MAX_QUERY_LENGTH` | `120` chars | `MealToolRegistry` max `query` length for `lookup_food_defaults` |
| `MAX_PORTION_AMOUNT` | `10_000.0` | `MealToolRegistry` max `amount` for `convert_portion` |

## Planned for EP04 (prototype v7, D115, D119; not implemented yet)
- The analyzer is called only after the user's consent that names the provider and its host ([spec 7.4](../spec.md#74-safety-privacy-and-resilience-level-a), [T10.39](../tasks/C10/T10.39-ai-settings-and-consent.md)).
- Threat hardening and a red-team set ([T05.13](../tasks/C05/T05.13-meal-ai-threat-hardening.md)); a decision-model pre-check is only measured in EP04 ([research 0005](../research/0005-decision-models-meal-pre-check.md)).

## Open Questions
- Whether to bound per-unit macros for `natural_unit = ml` (liquid density varies, e.g., honey/syrups exceed `1.0 g/ml`, so no per-`ml` mass cap is enforced yet).

## Out of Scope
- **Known follow-up:** [T03.12](../tasks/C03/T03.12-food-defaults-library.md) adds the `:core:data` local food-defaults store implementing `FoodDefaultsSource`.
- Android HTTP engine: the apps already ship `ktor-client-android` (EP03); EP04 reuses it for `:llm:openai-compat` ([T10.39](../tasks/C10/T10.39-ai-settings-and-consent.md)).
- Native Anthropic Messages API adapter (`:meal-ai:anthropic`) for prompt caching (tracked as `[idea]` in [journal D61](../journal.md)).
