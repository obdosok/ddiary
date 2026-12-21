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
    /** Sugars on the same basis as the carbs text; empty means unknown (T04.60). */
    val sugarsText: String = "",
    val sugarsExact: Double? = null,
    val isDish: Boolean = false,
    val macroSource: MacroSource = MacroSource.MANUAL,
    val gramsText: String = "",
    val per100g: Boolean = false,
    val macroAnchor: MacroAnchor? = null,
)

internal fun MealComponentDraft.countValue(): Double? = countExact ?: parseMealNumber(countText)

internal fun MealComponentDraft.carbsValue(): Double? = perUnitMacro(carbsExact, carbsText)

internal fun MealComponentDraft.proteinValue(): Double? = perUnitMacro(proteinExact, proteinText)

internal fun MealComponentDraft.fatValue(): Double? = perUnitMacro(fatExact, fatText)

internal fun MealComponentDraft.gramsLimit(): Double? = when (unit) {
    NaturalUnit.G -> 1.0
    else -> gramsPerUnit?.takeIf { it.isFinite() && it > 0.0 }
}

internal fun MealComponentDraft.toMealComponentOrNull(): MealComponent? {
    val trimmedName = nameText.trim()
    val count = countValue()?.takeIf { it.isFinite() && it > 0.0 }
    val carbs = macroField(carbsValue())
    val protein = macroField(proteinValue())
    val fat = macroField(fatValue())
    val macros = if (carbs.error == null && protein.error == null && fat.error == null) {
        Macronutrients(
            carbsGrams = requireNotNull(carbs.value),
            proteinGrams = requireNotNull(protein.value),
            fatGrams = requireNotNull(fat.value),
        )
    } else {
        null
    }
    val limit = gramsLimit()
    val fits = gramsError() == null && sugarsError() == null && (macros == null || limit == null ||
        macros.carbsGrams + macros.proteinGrams + macros.fatGrams <= limit + GRAMS_TOLERANCE)
    return if (trimmedName.isNotEmpty() && count != null && macros != null) {
        if (fits && hasFiniteTotals(count, macros)) {
            MealComponent(
                name = trimmedName,
                naturalUnit = unit,
                unitCount = count,
                macrosPerUnit = macros,
                gramsPerUnit = limit,
                texture = texture,
                isDish = isDish,
                sugarsShare = sugarsShareOrNull(),
                macroSource = macroSource,
            )
        } else {
            null
        }
    } else {
        null
    }
}

internal fun MealComponentDraft.validationErrors(): MealComponentErrors {
    val nameError = if (nameText.isBlank()) MealValidationError.NameRequired else null
    val count = countValue()
    val carbs = macroField(carbsValue())
    val protein = macroField(proteinValue())
    val fat = macroField(fatValue())
    val countError = validationCountError(count, carbs, protein, fat)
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
        sugars = sugarsError(),
        overWeight = overWeight,
        grams = gramsError(),
    )
}

private fun validationCountError(
    count: Double?,
    carbs: MacroField,
    protein: MacroField,
    fat: MacroField,
): MealValidationError? = when {
    count == null || !count.isFinite() -> MealValidationError.NotANumber
    count <= 0.0 -> MealValidationError.NotPositive
    carbs.error == null && protein.error == null && fat.error == null &&
        !hasFiniteTotals(
            count,
            Macronutrients(
                carbsGrams = requireNotNull(carbs.value),
                proteinGrams = requireNotNull(protein.value),
                fatGrams = requireNotNull(fat.value),
            ),
        ) -> MealValidationError.NotANumber
    else -> null
}

private fun hasFiniteTotals(count: Double, macros: Macronutrients): Boolean {
    val carbs = count * macros.carbsGrams
    val protein = count * macros.proteinGrams
    val fat = count * macros.fatGrams
    return carbs.isFinite() && protein.isFinite() && fat.isFinite() &&
        (carbs + protein + fat).isFinite()
}

private data class MacroField(val value: Double?, val error: MealValidationError?)

private fun macroField(value: Double?): MacroField {
    return when {
        value == null || !value.isFinite() -> MacroField(null, MealValidationError.NotANumber)
        value < 0.0 -> MacroField(null, MealValidationError.Negative)
        else -> MacroField(value, null)
    }
}
