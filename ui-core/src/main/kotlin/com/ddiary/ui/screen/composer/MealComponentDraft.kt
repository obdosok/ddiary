package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.GRAMS_TOLERANCE
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit

data class MealComponentDraft(
    val key: Long,
    val nameText: String = "",
    val countText: String = "",
    val countExact: Double? = null,
    val unit: NaturalUnit = NaturalUnit.G,
    val carbsText: String = "",
    val carbsExact: Double? = null,
    val proteinText: String = "",
    val proteinExact: Double? = null,
    val fatText: String = "",
    val fatExact: Double? = null,
    val gramsPerUnit: Double? = null,
    val texture: MealTexture? = null,
    val isDish: Boolean = false,
    val macroSource: MacroSource = MacroSource.MANUAL,
)

internal fun MealComponentDraft.countValue(): Double? = countExact ?: parseMealNumber(countText)

internal fun MealComponentDraft.carbsValue(): Double? = carbsExact ?: parseMealNumber(carbsText)

internal fun MealComponentDraft.proteinValue(): Double? = proteinExact ?: parseMealNumber(proteinText)

internal fun MealComponentDraft.fatValue(): Double? = fatExact ?: parseMealNumber(fatText)

internal fun MealComponentDraft.gramsLimit(): Double? = when (unit) {
    NaturalUnit.G -> 1.0
    else -> gramsPerUnit?.takeIf { it.isFinite() && it > 0.0 }
}

internal fun MealComponentDraft.toMealComponentOrNull(): MealComponent? {
    val trimmedName = nameText.trim()
    val count = countValue()?.takeIf { it.isFinite() && it > 0.0 }
    val macros = macrosValueOrNull()
    val limit = gramsLimit()
    val fits = macros == null || limit == null ||
        macros.carbsGrams + macros.proteinGrams + macros.fatGrams <= limit + GRAMS_TOLERANCE
    return if (trimmedName.isNotEmpty() && count != null && macros != null) {
        if (fits) {
            MealComponent(
                name = trimmedName,
                naturalUnit = unit,
                unitCount = count,
                macrosPerUnit = macros,
                gramsPerUnit = limit,
                texture = texture,
                isDish = isDish,
                macroSource = macroSource,
            )
        } else {
            null
        }
    } else {
        null
    }
}

private fun MealComponentDraft.macrosValueOrNull(): Macronutrients? {
    val carbs = carbsValue()?.takeIf { it.isFinite() && it >= 0.0 }
    val protein = proteinValue()?.takeIf { it.isFinite() && it >= 0.0 }
    val fat = fatValue()?.takeIf { it.isFinite() && it >= 0.0 }
    return if (carbs != null && protein != null && fat != null) {
        Macronutrients(carbsGrams = carbs, proteinGrams = protein, fatGrams = fat)
    } else {
        null
    }
}

internal fun MealComponentDraft.validationErrors(): MealComponentErrors {
    val nameError = if (nameText.isBlank()) MealValidationError.NameRequired else null
    val count = countValue()
    val countError = when {
        count == null || !count.isFinite() -> MealValidationError.NotANumber
        count <= 0.0 -> MealValidationError.NotPositive
        else -> null
    }
    val carbs = macroValue(carbsExact, carbsText)
    val protein = macroValue(proteinExact, proteinText)
    val fat = macroValue(fatExact, fatText)
    val overWeight = if (
        carbs.error == null && protein.error == null && fat.error == null
    ) {
        val limit = gramsLimit()
        val sum = requireNotNull(carbs.value) + requireNotNull(protein.value) + requireNotNull(fat.value)
        if (limit != null && sum > limit + GRAMS_TOLERANCE) {
            MealValidationError.OverWeight(limit)
        } else {
            null
        }
    } else {
        null
    }
    return MealComponentErrors(
        name = nameError,
        count = countError,
        carbs = carbs.error,
        protein = protein.error,
        fat = fat.error,
        overWeight = overWeight,
    )
}

private data class MacroField(val value: Double?, val error: MealValidationError?)

private fun macroValue(exact: Double?, text: String): MacroField {
    val value = exact ?: parseMealNumber(text)
    return when {
        value == null || !value.isFinite() -> MacroField(null, MealValidationError.NotANumber)
        value < 0.0 -> MacroField(null, MealValidationError.Negative)
        else -> MacroField(value, null)
    }
}
