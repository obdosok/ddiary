# Module Spec: `:meal-ai` — `LlmClient` Transport Port

Level A KMP module (`com.ddiary.mealai`) depending only on `:core:domain`. See [docs/architecture.md Sections 2.2 & 3.4](../architecture.md#34-two-layer-llm-boundary-meal-ai) and [ADR 0001](../adr/0001-architecture-and-ai-boundary.md).

## Why
- Decouple AI meal estimation from external multimodal LLM providers (Gemini, OpenAI, Claude) behind a minimal transport port.
- Enable deterministic, offline JVM tests via `FakeLlmClient` without network calls or provider SDKs.

## Public Types & Port (`com.ddiary.mealai`)
- `class LlmImage(val bytes: ByteArray, val mimeType: String)`
  - Validates `bytes.isNotEmpty()` and `mimeType.isNotBlank()` (throws `IllegalArgumentException` on violation).
  - Implements explicit value-based `equals` and `hashCode` using `contentEquals` / `contentHashCode` on `bytes` and equality on `mimeType`.
  - `toString()` reports byte size and `mimeType` (e.g., `LlmImage(size=..., mimeType=...)`) and **never** includes raw byte contents.
- `data class LlmRequest(val text: String, val jsonSchema: String, val photo: LlmImage? = null)`
  - Validates `text.isNotBlank() || photo != null` and `jsonSchema.isNotBlank()` (throws `IllegalArgumentException` on violation).
- `data class LlmResponse(val rawOutput: String)`
- `interface LlmClient`
  - `suspend fun complete(request: LlmRequest): LlmResponse`

## Test Double (`commonTest`)
- Deterministic `FakeLlmClient` implementing `LlmClient` in `commonTest`, recording received `LlmRequest`s and returning scripted `LlmResponse`s (or throwing scripted failures) without network I/O.
- `LlmClientContractTest` exercising `LlmImage`, `LlmRequest`, `LlmResponse`, and `LlmClient` through `FakeLlmClient`.

## Constraints
- Level A KMP module (`jvm()` target matching `:core:domain`), depending only on `:core:domain`.
- Transport layer only: no provider adapters, no Ktor/HTTP dependencies, no prompts, and no glucose/PII fields.

## Out of Scope
- Provider adapters (Gemini, OpenAI, Claude), Ktor HTTP client setup, `MealVisionAnalyzer`, prompt templates, request caching, guardrails, and `BarcodeFoodLookup`.
