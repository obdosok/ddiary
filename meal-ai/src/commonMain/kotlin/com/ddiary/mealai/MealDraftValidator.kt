package com.ddiary.mealai

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDraft
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.llm.DosingAdviceGuardrail
import com.ddiary.llm.LlmResponseSchema
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer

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
    private const val TEXTURE_UNKNOWN = "unknown"

    // Printed and estimated sugars round independently of carbs; spec 0002 allows this much excess before rejecting.
    private const val SUGARS_TOLERANCE_MIN_G = 0.5
    private const val SUGARS_TOLERANCE_FRACTION = 0.05

    private val strictJson = Json {
        ignoreUnknownKeys = false
        isLenient = false
    }

    val responseSchema: LlmResponseSchema = MealDraftSchema.responseSchema

    fun parseAndValidate(
        rawJson: String,
        mode: MealAnalysisMode = MealAnalysisMode.MEAL,
    ): DraftValidationOutcome = try {
        validateDto(strictJson.decodeFromString<MealDraftDto>(rawJson), mode)
    } catch (_: SerializationException) {
        DraftValidationOutcome.Invalid("Reply is not valid JSON for the required schema")
    } catch (e: DraftRejected) {
        DraftValidationOutcome.Invalid(e.message.orEmpty())
    } catch (_: IllegalArgumentException) {
        DraftValidationOutcome.Invalid("Draft breaks a domain rule")
    }

    private fun validateDto(dto: MealDraftDto, mode: MealAnalysisMode): DraftValidationOutcome {
        val dishName = MealTextSanitizer.clean(dto.dishName)
        val notes = MealTextSanitizer.clean(dto.notes)
        ensure(dishName.isNotEmpty() && dishName.length <= MAX_NAME_LENGTH) {
            "dish_name must be non-blank and at most $MAX_NAME_LENGTH characters"
        }
        ensure(notes.length <= MAX_NOTES_LENGTH) { "notes must be at most $MAX_NOTES_LENGTH characters" }
        ensurePlain("dish_name", dishName)
        ensurePlain("notes", notes)
        ensure(dto.components.size in 1..MAX_COMPONENTS) {
            "components must contain between 1 and $MAX_COMPONENTS items"
        }
        ensure(mode != MealAnalysisMode.LABEL || dto.components.size == 1) {
            "label mode must return exactly one component, got ${dto.components.size}"
        }
        val source = if (mode == MealAnalysisMode.LABEL) MacroSource.LABEL else MacroSource.LLM
        val components = dto.components.mapIndexed { index, item -> toComponent(index, item, mode, source) }

        val allTexts = listOf(dishName, notes) + components.map { it.name }
        return if (DosingAdviceGuardrail.containsDosingAdvice(allTexts)) {
            DraftValidationOutcome.Invalid(
                reason = "Response contains prohibited advice",
                isDosingAdvice = true,
            )
        } else {
            DraftValidationOutcome.Valid(
                draft = MealDraft(name = dishName, components = components, notes = notes),
                confidence = dto.confidence,
            )
        }
    }

    private fun toComponent(
        index: Int,
        item: MealComponentDto,
        mode: MealAnalysisMode,
        source: MacroSource,
    ): MealComponent {
        val name = MealTextSanitizer.clean(item.name)
        ensure(name.isNotEmpty() && name.length <= MAX_NAME_LENGTH) {
            "Component[$index] name must be non-blank and at most $MAX_NAME_LENGTH characters"
        }
        ensurePlain("Component[$index] name", name)
        val unit = parseBuiltInUnit(index, item)
        ensure(mode != MealAnalysisMode.LABEL || unit == NaturalUnit.G) {
            "Component[$index] label mode requires natural_unit g"
        }
        checkNumbers(index, unit, item)
        val texture = parseTexture(index, item)
        val sugarsShare = sugarsShare(index, item)
        return try {
            MealComponent(
                name = name,
                naturalUnit = unit,
                unitCount = item.unitCount,
                macrosPerUnit = Macronutrients(
                    carbsGrams = item.carbsPerUnitG,
                    proteinGrams = item.proteinPerUnitG,
                    fatGrams = item.fatPerUnitG,
                ),
                gramsPerUnit = item.totalGrams?.let { it / item.unitCount },
                texture = texture,
                isDish = item.isDish,
                macroSource = source,
                sugarsShare = sugarsShare,
            )
        } catch (e: IllegalArgumentException) {
            throw DraftRejected("Component[$index] breaks a domain rule", e)
        }
    }

    private fun parseTexture(index: Int, item: MealComponentDto): MealTexture? {
        val code = item.texture.trim().lowercase()
        if (code == TEXTURE_UNKNOWN) return null
        return MealTexture.fromCode(code)
            ?: throw DraftRejected("Component[$index] texture is not one of liquid, soft, solid, unknown")
    }

    /** Free sugars over total carbohydrate; null when sugars are missing or carbs are 0 (spec 0002). */
    private fun sugarsShare(index: Int, item: MealComponentDto): Double? {
        val sugars = item.sugarsPerUnitG?.takeIf { it.isFinite() } ?: return null
        val carbs = item.carbsPerUnitG
        ensure(sugars >= 0.0) { "Component[$index] sugars_per_unit_g must not be negative" }
        // Judged on the component's total grams, so the 0.5 g floor is not multiplied away by per-gram units.
        val excessGrams = (sugars - carbs) * item.unitCount
        val toleranceGrams = maxOf(SUGARS_TOLERANCE_MIN_G, SUGARS_TOLERANCE_FRACTION * carbs * item.unitCount)
        ensure(excessGrams <= toleranceGrams) {
            "Component[$index] sugars_per_unit_g must not exceed carbs_per_unit_g"
        }
        return if (carbs > 0.0) (sugars / carbs).coerceAtMost(1.0) else null
    }

    private fun parseBuiltInUnit(index: Int, item: MealComponentDto): NaturalUnit {
        val rawUnit = item.naturalUnit.trim()
        if (rawUnit.isEmpty()) {
            throw DraftRejected(
                "Component[$index] natural_unit is not a valid canonical unit code",
            )
        }
        val unit = NaturalUnit.fromCode(rawUnit)
        if (!unit.isBuiltIn) {
            throw DraftRejected(
                "Component[$index] natural_unit is not a valid canonical unit code",
            )
        }
        return unit
    }

    private fun checkNumbers(index: Int, unit: NaturalUnit, item: MealComponentDto) {
        val maxUnitCount = if (unit == NaturalUnit.G || unit == NaturalUnit.ML) {
            MAX_TOTAL_GRAMS
        } else {
            MAX_UNIT_COUNT
        }
        ensure(item.unitCount.isFinite() && item.unitCount > 0.0 && item.unitCount <= maxUnitCount) {
            "Component[$index] unit_count must be finite in (0, $maxUnitCount]"
        }
        val macros = listOf(item.carbsPerUnitG, item.proteinPerUnitG, item.fatPerUnitG)
        ensure(macros.all { it.isFinite() && it >= 0.0 }) {
            "Component[$index] macros per unit must be finite and non-negative"
        }
        ensure(macros.none { it > MAX_MACRO_PER_UNIT_G }) {
            "Component[$index] macros per unit must be at most $MAX_MACRO_PER_UNIT_G"
        }
        val total = item.totalGrams
        ensure(total == null || (total.isFinite() && total > 0.0 && total <= MAX_TOTAL_GRAMS)) {
            "Component[$index] total_grams must be null or finite in (0, $MAX_TOTAL_GRAMS]"
        }
    }

    private fun ensurePlain(field: String, text: String) {
        MealTextSanitizer.nonPlainReason(text)?.let { throw DraftRejected("$field $it; use plain text only") }
    }

    private inline fun ensure(condition: Boolean, reason: () -> String) {
        if (!condition) throw DraftRejected(reason())
    }

    private class DraftRejected(message: String, cause: Throwable? = null) :
        IllegalArgumentException(message, cause)

    private object ConfidenceSerializer :
        JsonTransformingSerializer<MealConfidence>(MealConfidence.serializer()) {
        override fun transformDeserialize(element: JsonElement): JsonElement {
            // The tree decoder would otherwise accept an unquoted literal as an enum name.
            if (element !is JsonPrimitive || !element.isString) {
                throw SerializationException("confidence must be a JSON string")
            }
            return JsonPrimitive(element.content.trim().lowercase())
        }
    }

    @Serializable
    private data class MealDraftDto(
        @SerialName("dish_name") val dishName: String,
        val components: List<MealComponentDto>,
        @Serializable(with = ConfidenceSerializer::class) val confidence: MealConfidence,
        val notes: String,
    )

    @Serializable
    private data class MealComponentDto(
        val name: String,
        @SerialName("is_dish") val isDish: Boolean,
        @SerialName("natural_unit") val naturalUnit: String,
        @SerialName("unit_count") val unitCount: Double,
        @SerialName("carbs_per_unit_g") val carbsPerUnitG: Double,
        @SerialName("protein_per_unit_g") val proteinPerUnitG: Double,
        @SerialName("fat_per_unit_g") val fatPerUnitG: Double,
        @SerialName("total_grams") val totalGrams: Double?,
        val texture: String = TEXTURE_UNKNOWN,
        @SerialName("sugars_per_unit_g") val sugarsPerUnitG: Double? = null,
    )
}
