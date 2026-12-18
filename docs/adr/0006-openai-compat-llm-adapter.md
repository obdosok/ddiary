# ADR 0006: OpenAI-Compatible LLM Adapter, Streaming Port, and Dev CLI (`:meal-ai:openai-compat`)

## Status

Accepted (2026-12-10)

## Based on research

none

## Context

`ddiary` defines a two-layer LLM boundary in `:meal-ai` ([ADR 0001](0001-architecture-and-ai-boundary.md)): a provider-agnostic transport port (`LlmClient`) and a domain service (`MealVisionAnalyzer`) enforcing strict Structured Output, guardrails, and deterministic calorie math.

To implement real multimodal meal analysis (`T05.5`) across cloud providers (OpenAI, Anthropic Claude via its OpenAI-compatible endpoint `https://api.anthropic.com/v1/`, Gemini OpenAI-compatible endpoint) and local models (Ollama `http://localhost:11434/v1`) without violating `:meal-ai`'s Konsist boundary (no Ktor or provider SDK types in `:meal-ai`), we need to decide:

1. **Adapter module placement and HTTP engine ownership:** Where the Ktor-based adapter lives and how HTTP engines are supplied across JVM tests (`MockEngine`), the dev CLI (`CIO`), and future Android/iOS targets.
2. **Cross-provider request defaults:** How one OpenAI-compatible client remains compatible with OpenAI, Anthropic's OpenAI-compatible endpoint, and Ollama without provider-specific forks.
3. **Tool calling, streaming, and consumption bounds:** How read-only nutrition helper tools, streaming progress events, dosing-advice guardrails, image size limits, and token budgets are enforced safely within Level A.
4. **Locale ownership:** How `AppLocale` is introduced for localized prompts without duplicating ownership across tasks.

## Decision

1. **New Level A KMP module `:meal-ai:openai-compat` (Component `C05`):**
   - Depends only on `:meal-ai`, `:core:domain`, and owner-approved KMP libraries (`kotlinx-coroutines-core`, `kotlinx-serialization-json`, `ktor-client-core`, [journal D52](../journal.md)).
   - **Does not bundle an HTTP engine.** It accepts an injected Ktor `HttpClient` (or `HttpClientEngine`) so unit tests inject `ktor-client-mock` (`MockEngine`), the dev CLI injects `ktor-client-cio`, and Android/iOS composition roots inject their platform engines in later tasks.
   - `:meal-ai` remains free of Ktor and provider SDK imports (enforced by `:arch-test` Konsist rules).

2. **Dev-only JVM CLI module `:tools:meal-ai-cli` (Component `C05`, not part of any app):**
   - Depends on `:meal-ai`, `:meal-ai:openai-compat`, `:core:domain`, and `ktor-client-cio` (approved for `:tools:meal-ai-cli` only).
   - Reads `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL`, `LLM_TIMEOUT_SECONDS`, and `LLM_MAX_TOKENS` from environment variables, wraps the key in `:core:domain` `ApiKey` (masked in all output), never reads/writes/prints `.env`, and streams tool/delta/done events plus draft, model, latency, and token usage to stdout.

3. **Provider-neutral `LlmClient` port extensions in `:meal-ai`:**
   - Extend `LlmClient` with provider-neutral conversation messages (system, user with optional `LlmImage`, assistant with optional tool calls, tool results), tool definitions and tool calls, typed `LlmFinishReason` (`STOP`, `LENGTH`, `TOOL_CALLS`, `REFUSAL`), `LlmUsage` (`inputTokens`, `outputTokens`), mandatory `maxTokens` (default `4096`), optional `maxAttempts` request cap paired with `attempts` reporting on `LlmResponse` and `LlmTransportException`, and a streaming method returning `Flow<LlmStreamEvent>` (`ToolStart`, `Delta`, `Done`).
   - Enforce `LlmImage.MAX_BYTES = 3_670_016` (3.5 MiB) at construction so base64-encoded payloads stay under the smallest per-image limit across in-scope providers (5 MB base64 ceiling on Anthropic Bedrock / 10 MB direct Anthropic API; 20 MB on OpenAI), and `MealAnalysisInput.MAX_TEXT_LENGTH = 500` (lowered from 2000 in T05.13, see [spec 0002](../specs/0002-meal-ai.md)).

4. **Cross-provider OpenAI-compatible defaults in `:meal-ai:openai-compat`:**
   - Send strict-mode JSON Schema (`response_format` with `type: "json_schema"`, `strict: true`, every property in `required`, `additionalProperties: false`, optional fields typed as nullable); never use `json_object` or `text`.
   - `temperature` and `top_p` are omitted so one request body stays valid across every in-scope provider and model.
   - Send `tool_choice: "auto"` when tools are present (never force a specific tool).
   - Always validate tool-call arguments locally against each tool's schema (Anthropic's OpenAI-compatible endpoint ignores tool `strict`).
   - Detect refusal from `finish_reason` (never rely on `message.refusal`, which is empty on Anthropic's OpenAI-compatible endpoint).
   - Always send `max_tokens` (default `4096` so Claude models with default thinking enabled do not truncate multi-component responses).
   - Enforce explicit connect/request timeouts and bounded exponential-backoff retries only for HTTP `429`, `5xx`, and transient network errors; fail immediately on `400`, `401`, and `403`.

5. **Guardrails, prompt/schema contract, and read-only tools in `MealVisionAnalyzer` (`:meal-ai`):**
   - Use a single English prompt template parameterized by the target language (`en`/`ru`, unsupported tags fall back to `en`); only `dish_name`, component `name`s, and `notes` (estimation assumptions, max 200 chars) are localized, while JSON keys, numbers, and `natural_unit` (closed canonical enum: `g`, `ml`, `tsp`, `tbsp`, `cup`, `piece`, `slice`, `bowl`) stay language-neutral.
   - Validate structured JSON output, non-negative/bounded macros, macros-not-exceeding-grams invariant, and deterministic `:core:domain` `kcal` recomputation.
   - Enforce a hard per-analysis cap of `MAX_CALL_BUDGET = 8` provider attempts across all tool rounds, validation retries, and transport retries combined (returning `MealAiError.CallBudgetExceeded` with zero further requests when exhausted).
   - Run a deterministic dosing-advice check over all free-text output fields (dish name, component names, notes) in English and Russian; any match is a validation failure (retry up to 2 times with error feedback, then return typed `MealAiError`).
   - Keep all food/unit reference data out of Kotlin main code behind a read-only `FoodDefaultsSource` port queried by the allowlist-only tools (`lookup_food_defaults`, `convert_portion`, zero diary/health data access, local argument schema validation, unknown-tool and unknown-conversion error reporting to the model, `max_tool_rounds = 4`, fixed output truncation). `:tools:meal-ai-cli` loads a sourced JSON file; production `:core:data` food library wiring is deferred to `T05.4`.

6. **`AppLocale` prerequisite slice in `:core:domain`:**
   - Introduce `AppLocale` (`SystemDefault`, `Explicit(languageTag)`) in `:core:domain` as part of `T05.5` (removed from `T01.11` so the type has one owner).
   - Callers (CLI, later UI) resolve `SystemDefault` to a language tag; `MealVisionAnalyzer` selects the localized prompt (`en` / `ru`) and falls back to English for unsupported tags.

## Consequences

### Positive
- One KMP adapter serves OpenAI, Anthropic Claude (OpenAI-compatible endpoint), Gemini OpenAI-compatible endpoints, and local Ollama via base URL and model configuration alone.
- `:meal-ai` stays completely decoupled from Ktor and HTTP engines; all domain, guardrail, retry, and tool-calling logic runs fast deterministic offline tests via `FakeLlmClient` and `MockEngine`.
- Strict consumption bounds (`LlmImage.MAX_BYTES`, `max_tokens`, timeouts, bounded retries, `max_tool_rounds`) and read-only allowlisted tools mitigate OWASP LLM06 and LLM10 without weakening the Lethal Trifecta boundary.

### Negative
- Anthropic's OpenAI-compatible endpoint is intended primarily for testing and does not expose native features such as prompt caching; a dedicated `:meal-ai:anthropic` adapter behind `LlmClient` may be added later ([journal D61](../journal.md)).
- Callers must supply an HTTP engine (`ktor-client-cio` in CLI, platform engine in Android/iOS apps) rather than getting one transitively from `:meal-ai:openai-compat`.

## Rejected Alternatives

- **Put Ktor directly in `:meal-ai`:** Violates `:arch-test` Konsist rules and couples the port/domain module to HTTP transport libraries.
- **Bundle `ktor-client-cio` inside `:meal-ai:openai-compat`:** Forces a JVM/CIO engine onto Android/iOS targets before platform engines are approved.
- **Separate provider SDK modules upfront (OpenAI SDK, Anthropic SDK, Gemini SDK):** Adds unapproved dependencies and duplicates wire handling when one OpenAI-compatible Ktor client covers cloud providers and local Ollama.
- **Keep `max_tokens = 1024`:** Causes premature `finish_reason = length` truncation on Claude 5 models where thinking tokens count toward `max_tokens`.
