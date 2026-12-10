# Module Spec: `:meal-ai` — LLM Transport Port & Barcode Food Lookup

Level A KMP module (`com.ddiary.mealai`) depending only on `:core:domain` (and `:core:data` when request caching / food defaults are wired). See [docs/spec.md Sections 3.2 & 7](../spec.md#32-meals-level-a), [docs/architecture.md Sections 2.2 & 3.4](../architecture.md#34-two-layer-llm-boundary-meal-ai), and [ADR 0001](../adr/0001-architecture-and-ai-boundary.md).

## Why
- Decouple AI meal estimation from external multimodal LLM providers (Gemini, OpenAI, Claude) behind a minimal transport port (`LlmClient`) testable offline via `FakeLlmClient`.
- Provide a provider-agnostic barcode nutrition lookup contract (`BarcodeFoodLookup`) with Open Food Facts as primary provider and clean fallback support.
- Enforce Human-in-the-Loop meal drafts with deterministic calorie math (`:core:domain`) and zero glucose/PII transmission.

## Public Types & Ports (`com.ddiary.mealai`)

### Layer 1: `LlmClient` Transport Port *(implemented in T05.1)*
- `class LlmImage(val bytes: ByteArray, val mimeType: String)`
  - Validates `bytes.isNotEmpty()` and `mimeType.isNotBlank()` (throws `IllegalArgumentException` on violation).
  - Explicit value-based `equals`/`hashCode` (`contentEquals`/`contentHashCode` on `bytes`, equality on `mimeType`).
  - `toString()` reports byte size and `mimeType` and **never** includes raw byte contents.
- `data class LlmRequest(val text: String, val jsonSchema: String, val photo: LlmImage? = null)`
  - Validates `text.isNotBlank() || photo != null` and `jsonSchema.isNotBlank()`.
- `data class LlmResponse(val rawOutput: String)`
- `interface LlmClient { suspend fun complete(request: LlmRequest): LlmResponse }`
- Test double in `commonTest`: deterministic `FakeLlmClient` recording requests and returning scripted responses/failures.

### Barcode Food Lookup (`BarcodeFoodLookup`) *(T05.2, T05.3)*
- `Barcode(val value: String)` — non-blank, normalized barcode string (digits/standard EAN/UPC characters; rejects blank/control/whitespace).
- `FoodProduct(val barcode: Barcode, val name: String, val brand: String?, val per100g: Macronutrients, val servingSizeGrams: Double?, val provider: String)` — normalized per-100 g macros using `:core:domain` `Macronutrients` (deterministic `kcal`).
- `interface BarcodeFoodLookup { suspend fun lookup(barcode: Barcode): BarcodeLookupResult }` where `BarcodeLookupResult` is a sealed result (`Found(product)`, `NotFound`, `Error(error: DomainError)`).
- **Fallback chain:** `CompositeBarcodeFoodLookup(providers: List<BarcodeFoodLookup>)` queries providers in order (primary: Open Food Facts via Ktor; future fallbacks: FoodRepo, OpenNutrition, USDA FoodData Central), returning the first `Found` result and degrading gracefully on network/provider errors.
- Test double in `commonTest`: deterministic `FakeBarcodeFoodLookup` for offline unit tests.

### Meal Draft Composer Controller *(T05.4)*
- Pure KMP state holder / use-case managing an editable meal draft (`List<MealComponent>`, portion scale factor, total `Macronutrients` / `kcal`).
- Supports adding components manually, from `BarcodeFoodLookup` (by entered weight in grams), or from embedded `FoodDefault` records (natural units like 1 egg, 1 slice of bread, 100 g staples).
- Never auto-saves drafts; recalculates `kcal` deterministically on every edit or portion-slider adjustment.

## Constraints
- Level A KMP module (`commonMain` / `jvm()` target); zero dependencies on Level B or Level F modules.
- Strict privacy boundary ([docs/security/threat-model.md](../security/threat-model.md)): no glucose history, insulin history, or PII fields anywhere in `:meal-ai` types or requests.
- Untrusted external responses (Open Food Facts JSON, LLM responses) are parsed and validated at the adapter boundary; negative/non-finite macros are rejected.

## Out of Scope (Deferred to HW5)
- Concrete LLM provider adapters (Gemini, OpenAI, Claude), `MealVisionAnalyzer`, Structured Output JSON Schema, prompt templates, validation retry loops, and tool-calling — these will be designed and broken down during the HW5 run.
