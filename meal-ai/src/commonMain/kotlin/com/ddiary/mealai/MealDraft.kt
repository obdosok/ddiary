package com.ddiary.mealai

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDraft
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.llm.DosingAdviceGuardrail
import com.ddiary.llm.LlmImage
import com.ddiary.llm.LlmResponseSchema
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
        require(text == null || text.length <= MAX_TEXT_LENGTH) {
            "MealAnalysisInput text length (${text?.length}) exceeds maximum of $MAX_TEXT_LENGTH characters"
        }
    }

    companion object {
        const val MAX_TEXT_LENGTH: Int = 2000
    }
}

enum class MealConfidence {
    HIGH,
    MEDIUM,
    LOW,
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
    data object CallBudgetExceeded : MealAiError
    data class TransportFailure(val statusCode: Int?, val reason: String) : MealAiError
}

sealed interface MealAnalysisResult {
    data class Success(
        val draft: MealDraft,
        val confidence: MealConfidence,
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

    data class ValidationRetry(
        val attempt: Int,
        val reason: String,
    ) : MealAnalysisEvent

    data class Completed(val result: MealAnalysisResult) : MealAnalysisEvent
}

internal sealed interface DraftValidationOutcome {
    data class Valid(val draft: MealDraft, val confidence: MealConfidence) : DraftValidationOutcome
    data class Invalid(val reason: String, val isDosingAdvice: Boolean = false) : DraftValidationOutcome
}

internal object MealDraftValidator {
    private const val MAX_NAME_LENGTH = 120
    private const val MAX_NOTES_LENGTH = 200
    private const val MAX_COMPONENTS = 25
    private const val MAX_UNIT_COUNT = 100.0
    private const val MAX_MACRO_PER_UNIT_G = 500.0
    private const val MAX_TOTAL_GRAMS = 5000.0

    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    val responseSchema: LlmResponseSchema = MealDraftSchema.responseSchema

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
        components: List<MealComponent>,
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
                draft = MealDraft(name = dishName, components = components, notes = notes),
                confidence = confidence,
            )
        }
    }

    private fun validateComponents(items: List<MealComponentDto>): ComponentsCheck {
        val valid = mutableListOf<MealComponent>()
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
            else -> validateComponentNumbers(index, unit, item)
        }

        return if (error != null) {
            ComponentCheck.Invalid(error)
        } else {
            buildComponent(index, name, requireNotNull(unit), item)
        }
    }

    private fun buildComponent(
        index: Int,
        name: String,
        unit: NaturalUnit,
        item: MealComponentDto,
    ): ComponentCheck = try {
        ComponentCheck.Valid(
            MealComponent(
                name = name,
                naturalUnit = unit,
                unitCount = item.unitCount,
                macrosPerUnit = Macronutrients(
                    carbsGrams = item.carbsPerUnitG,
                    proteinGrams = item.proteinPerUnitG,
                    fatGrams = item.fatPerUnitG,
                ),
                totalGrams = item.totalGrams,
            ),
        )
    } catch (e: IllegalArgumentException) {
        ComponentCheck.Invalid("Component[$index] '$name': ${e.message}")
    }

    private fun validateComponentNumbers(
        index: Int,
        unit: NaturalUnit,
        item: MealComponentDto,
    ): String? {
        val macros = listOf(item.carbsPerUnitG, item.proteinPerUnitG, item.fatPerUnitG)
        val maxUnitCount = if (unit == NaturalUnit.G || unit == NaturalUnit.ML) {
            MAX_TOTAL_GRAMS
        } else {
            MAX_UNIT_COUNT
        }
        return when {
            !item.unitCount.isFinite() || item.unitCount <= 0.0 || item.unitCount > maxUnitCount ->
                "Component[$index] unit_count must be finite in (0, $maxUnitCount]"
            macros.any { it > MAX_MACRO_PER_UNIT_G } ->
                "Component[$index] macros per unit must be at most $MAX_MACRO_PER_UNIT_G"
            item.totalGrams != null &&
                (!item.totalGrams.isFinite() || item.totalGrams <= 0.0 || item.totalGrams > MAX_TOTAL_GRAMS) ->
                "Component[$index] total_grams must be null or finite in (0, $MAX_TOTAL_GRAMS]"
            else -> null
        }
    }

    private sealed interface ComponentCheck {
        data class Valid(val component: MealComponent) : ComponentCheck
        data class Invalid(val reason: String) : ComponentCheck
    }

    private sealed interface ComponentsCheck {
        data class Valid(val components: List<MealComponent>) : ComponentsCheck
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
