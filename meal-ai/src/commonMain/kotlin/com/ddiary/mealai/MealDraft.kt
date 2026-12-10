package com.ddiary.mealai

import com.ddiary.domain.Macronutrients
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

data class MealAnalysisInput(
    val text: String? = null,
    val photo: LlmImage? = null,
    val languageTag: String = "en",
) {
    init {
        require(!text.isNullOrBlank() || photo != null) {
            "MealAnalysisInput must include non-blank text or a photo"
        }
    }
}

enum class MealConfidence {
    HIGH,
    MEDIUM,
    LOW,
}

/** Closed canonical English unit codes used in the LLM JSON Schema (see docs/specs/0002-meal-ai.md). */
enum class NaturalUnit(val code: String) {
    G("g"),
    ML("ml"),
    TSP("tsp"),
    TBSP("tbsp"),
    CUP("cup"),
    PIECE("piece"),
    SLICE("slice"),
    BOWL("bowl"),
    ;

    companion object {
        private val byCode: Map<String, NaturalUnit> = entries.associateBy { it.code }

        fun fromCode(raw: String): NaturalUnit? = byCode[raw.trim().lowercase()]
    }
}

data class MealDraftComponent(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitCount: Double,
    val macrosPerUnit: Macronutrients,
    val totalGrams: Double?,
) {
    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = macrosPerUnit.carbsGrams * unitCount,
            proteinGrams = macrosPerUnit.proteinGrams * unitCount,
            fatGrams = macrosPerUnit.fatGrams * unitCount,
        )
}

/** Editable AI meal draft; never auto-saved (see docs/spec.md Section 7.3). */
data class MealDraft(
    val dishName: String,
    val components: List<MealDraftComponent>,
    val confidence: MealConfidence,
    val notes: String,
) {
    val totalMacros: Macronutrients
        get() = Macronutrients(
            carbsGrams = components.sumOf { it.totalMacros.carbsGrams },
            proteinGrams = components.sumOf { it.totalMacros.proteinGrams },
            fatGrams = components.sumOf { it.totalMacros.fatGrams },
        )
}

/** Telemetry metadata containing zero prompt/response text, health data, or secrets. */
data class MealAnalysisMetadata(
    val model: String?,
    val latencyMs: Long,
    val inputTokens: Int?,
    val outputTokens: Int?,
)

sealed interface MealAiError {
    data class ContractViolation(val reason: String) : MealAiError
    data class DosingAdviceRejected(val reason: String) : MealAiError
    data object Refusal : MealAiError
    data object Truncated : MealAiError
    data object ToolLoopLimitExceeded : MealAiError
    data class TransportFailure(val statusCode: Int?, val reason: String) : MealAiError
}

sealed interface MealAnalysisResult {
    data class Success(
        val draft: MealDraft,
        val metadata: MealAnalysisMetadata,
    ) : MealAnalysisResult

    data class Failure(val error: MealAiError) : MealAnalysisResult
}

sealed interface MealAnalysisEvent {
    data class ToolStart(
        val callId: String,
        val toolName: String,
        val argumentsJson: String,
    ) : MealAnalysisEvent

    data class ToolResult(
        val callId: String,
        val toolName: String,
        val output: String,
        val isError: Boolean,
    ) : MealAnalysisEvent

    data class Delta(val text: String) : MealAnalysisEvent

    data class Completed(val result: MealAnalysisResult) : MealAnalysisEvent
}

/** Transport-level exception thrown by `LlmClient` adapters without leaking secrets or health data. */
class LlmTransportException(
    val statusCode: Int?,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

internal sealed interface DraftValidationOutcome {
    data class Valid(val draft: MealDraft) : DraftValidationOutcome
    data class Invalid(val reason: String, val isDosingAdvice: Boolean = false) : DraftValidationOutcome
}

internal object DosingAdviceGuardrail {
    private val patterns: List<Regex> = listOf(
        Regex(
            """\b(insulin|bolus|basal|novorapid|humalog|fiasp|apidra|lantus|tresiba)\b""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""\b(inject|injection|dose|dosing|dosage)\b.*\b(unit|units|u)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b\d+([.,]\d+)?\s*(u|units?)\s+(of\s+)?(insulin|bolus|rapid)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(carb\s*ratio|icr|isf|correction\s*factor)\b""", RegexOption.IGNORE_CASE),
        Regex("""(инсулин\w*|болюс\w*|базал\w*|подкол\w*|укол\w*|дозировк\w*)""", RegexOption.IGNORE_CASE),
        Regex(
            """(ввести|введите|сделайте|колите|уколите).*\b\d+([.,]\d+)?\s*(ед\.?|единиц\w*)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """\b\d+([.,]\d+)?\s*(ед\.?|единиц\w*)\s*(инсулин\w*|болюс\w*|коротк\w*|ультракоротк\w*)""",
            RegexOption.IGNORE_CASE,
        ),
    )

    fun containsDosingAdvice(texts: List<String>): Boolean =
        texts.any { text -> patterns.any { pattern -> pattern.containsMatchIn(text) } }
}

internal object MealDraftValidator {
    private const val MAX_NAME_LENGTH = 120
    private const val MAX_NOTES_LENGTH = 200
    private const val MAX_COMPONENTS = 25
    private const val MAX_UNIT_COUNT = 100.0
    private const val MAX_MACRO_PER_UNIT_G = 500.0
    private const val MAX_TOTAL_GRAMS = 5000.0
    private const val GRAMS_TOLERANCE = 1e-6

    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    val responseSchema: LlmResponseSchema = LlmResponseSchema(
        name = "meal_draft",
        jsonSchema = """
            {
              "type": "object",
              "properties": {
                "dish_name": { "type": "string" },
                "components": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "name": { "type": "string" },
                      "natural_unit": {
                        "type": "string",
                        "enum": ["g", "ml", "tsp", "tbsp", "cup", "piece", "slice", "bowl"]
                      },
                      "unit_count": { "type": "number" },
                      "carbs_per_unit_g": { "type": "number" },
                      "protein_per_unit_g": { "type": "number" },
                      "fat_per_unit_g": { "type": "number" },
                      "total_grams": { "type": ["number", "null"] }
                    },
                    "required": [
                      "name",
                      "natural_unit",
                      "unit_count",
                      "carbs_per_unit_g",
                      "protein_per_unit_g",
                      "fat_per_unit_g",
                      "total_grams"
                    ],
                    "additionalProperties": false
                  }
                },
                "confidence": { "type": "string", "enum": ["high", "medium", "low"] },
                "notes": {
                  "type": "string",
                  "description": "Short statement of estimation assumptions (max 200 characters)."
                }
              },
              "required": ["dish_name", "components", "confidence", "notes"],
              "additionalProperties": false
            }
        """.trimIndent(),
    )

    fun parseAndValidate(rawJson: String): DraftValidationOutcome = try {
        validateDto(strictJson.decodeFromString<MealDraftDto>(rawJson))
    } catch (e: SerializationException) {
        DraftValidationOutcome.Invalid("Invalid JSON structure: ${e.message}")
    } catch (e: IllegalArgumentException) {
        DraftValidationOutcome.Invalid("Invalid JSON payload: ${e.message}")
    }

    private fun validateDto(dto: MealDraftDto): DraftValidationOutcome {
        val dishName = dto.dishName.trim()
        val notes = dto.notes.trim()
        val headerError = validateHeader(dishName, notes, dto.components.size)
        val confidence = parseConfidence(dto.confidence)
        val componentResults = if (headerError == null && confidence != null) {
            validateComponents(dto.components)
        } else {
            null
        }

        return when {
            headerError != null -> DraftValidationOutcome.Invalid(headerError)
            confidence == null -> DraftValidationOutcome.Invalid(
                "Invalid confidence '${dto.confidence}'; expected high, medium, or low",
            )
            componentResults is ComponentsCheck.Invalid -> DraftValidationOutcome.Invalid(componentResults.reason)
            else -> buildValidatedDraft(
                dishName = dishName,
                notes = notes,
                confidence = confidence,
                components = (componentResults as ComponentsCheck.Valid).components,
            )
        }
    }

    private fun buildValidatedDraft(
        dishName: String,
        notes: String,
        confidence: MealConfidence,
        components: List<MealDraftComponent>,
    ): DraftValidationOutcome {
        val allTexts = buildList {
            add(dishName)
            add(notes)
            components.forEach { add(it.name) }
        }
        return if (DosingAdviceGuardrail.containsDosingAdvice(allTexts)) {
            DraftValidationOutcome.Invalid(
                reason = "Response contains prohibited insulin dosing or medical advice",
                isDosingAdvice = true,
            )
        } else {
            DraftValidationOutcome.Valid(
                MealDraft(
                    dishName = dishName,
                    components = components,
                    confidence = confidence,
                    notes = notes,
                ),
            )
        }
    }

    private fun validateComponents(items: List<MealComponentDto>): ComponentsCheck {
        val valid = mutableListOf<MealDraftComponent>()
        var failure: String? = null
        for ((index, item) in items.withIndex()) {
            when (val check = validateComponent(index, item)) {
                is ComponentCheck.Valid -> valid.add(check.component)
                is ComponentCheck.Invalid -> {
                    failure = check.reason
                    break
                }
            }
        }
        return if (failure != null) ComponentsCheck.Invalid(failure) else ComponentsCheck.Valid(valid)
    }

    private fun validateHeader(dishName: String, notes: String, componentCount: Int): String? = when {
        dishName.isEmpty() || dishName.length > MAX_NAME_LENGTH ->
            "dish_name must be non-blank and at most $MAX_NAME_LENGTH characters"
        notes.length > MAX_NOTES_LENGTH ->
            "notes must be at most $MAX_NOTES_LENGTH characters"
        componentCount == 0 || componentCount > MAX_COMPONENTS ->
            "components must contain between 1 and $MAX_COMPONENTS items"
        else -> null
    }

    private fun parseConfidence(raw: String): MealConfidence? = when (raw.trim().lowercase()) {
        "high" -> MealConfidence.HIGH
        "medium" -> MealConfidence.MEDIUM
        "low" -> MealConfidence.LOW
        else -> null
    }

    private fun validateComponent(index: Int, item: MealComponentDto): ComponentCheck {
        val name = item.name.trim()
        val unit = NaturalUnit.fromCode(item.naturalUnit)
        val error = when {
            name.isEmpty() || name.length > MAX_NAME_LENGTH ->
                "Component[$index] name must be non-blank and at most $MAX_NAME_LENGTH characters"
            unit == null ->
                "Component[$index] natural_unit '${item.naturalUnit}' is not a valid canonical unit code"
            else -> validateComponentNumbers(index, item) ?: validateMacrosAgainstGrams(index, name, item)
        }

        return if (error != null) {
            ComponentCheck.Invalid(error)
        } else {
            ComponentCheck.Valid(
                MealDraftComponent(
                    name = name,
                    naturalUnit = requireNotNull(unit),
                    unitCount = item.unitCount,
                    macrosPerUnit = Macronutrients(
                        carbsGrams = item.carbsPerUnitG,
                        proteinGrams = item.proteinPerUnitG,
                        fatGrams = item.fatPerUnitG,
                    ),
                    totalGrams = item.totalGrams,
                ),
            )
        }
    }

    private fun validateComponentNumbers(index: Int, item: MealComponentDto): String? {
        val macros = listOf(item.carbsPerUnitG, item.proteinPerUnitG, item.fatPerUnitG)
        return when {
            !item.unitCount.isFinite() || item.unitCount <= 0.0 || item.unitCount > MAX_UNIT_COUNT ->
                "Component[$index] unit_count must be finite in (0, $MAX_UNIT_COUNT]"
            macros.any { !it.isFinite() || it < 0.0 || it > MAX_MACRO_PER_UNIT_G } ->
                "Component[$index] macros per unit must be finite in [0, $MAX_MACRO_PER_UNIT_G]"
            item.totalGrams != null &&
                (!item.totalGrams.isFinite() || item.totalGrams <= 0.0 || item.totalGrams > MAX_TOTAL_GRAMS) ->
                "Component[$index] total_grams must be null or finite in (0, $MAX_TOTAL_GRAMS]"
            else -> null
        }
    }

    private fun validateMacrosAgainstGrams(index: Int, name: String, item: MealComponentDto): String? {
        val totalGrams = item.totalGrams ?: return null
        val totalMacroGrams = (item.carbsPerUnitG + item.proteinPerUnitG + item.fatPerUnitG) * item.unitCount
        return if (totalMacroGrams > totalGrams + GRAMS_TOLERANCE) {
            "Component[$index] '$name' total macros ($totalMacroGrams g) exceed total_grams ($totalGrams g)"
        } else {
            null
        }
    }

    private sealed interface ComponentCheck {
        data class Valid(val component: MealDraftComponent) : ComponentCheck
        data class Invalid(val reason: String) : ComponentCheck
    }

    private sealed interface ComponentsCheck {
        data class Valid(val components: List<MealDraftComponent>) : ComponentsCheck
        data class Invalid(val reason: String) : ComponentsCheck
    }

    @Serializable
    private data class MealDraftDto(
        @SerialName("dish_name") val dishName: String,
        val components: List<MealComponentDto>,
        val confidence: String,
        val notes: String,
    )

    @Serializable
    private data class MealComponentDto(
        val name: String,
        @SerialName("natural_unit") val naturalUnit: String,
        @SerialName("unit_count") val unitCount: Double,
        @SerialName("carbs_per_unit_g") val carbsPerUnitG: Double,
        @SerialName("protein_per_unit_g") val proteinPerUnitG: Double,
        @SerialName("fat_per_unit_g") val fatPerUnitG: Double,
        @SerialName("total_grams") val totalGrams: Double?,
    )
}
