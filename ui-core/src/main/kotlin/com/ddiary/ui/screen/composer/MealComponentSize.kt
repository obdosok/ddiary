package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.NaturalUnit

internal fun MealComponentDraft.sizeGrams(size: MealSize): Double? = when (size) {
    MealSize.SMALL -> smallGrams
    MealSize.MEDIUM -> mediumGrams
    MealSize.LARGE -> largeGrams
}

internal fun MealComponentDraft.hasSizes(): Boolean = MealSize.entries.any { sizeGrams(it) != null }

internal fun MealComponentDraft.showsGrams(): Boolean = unit != NaturalUnit.G

internal fun MealComponentDraft.gramsError(): MealValidationError? {
    val typed = if (!showsGrams() || gramsText.isBlank()) null else parseMealNumber(gramsText)
    return when {
        !showsGrams() || gramsText.isBlank() -> null
        typed == null -> MealValidationError.NotANumber
        typed <= 0.0 -> MealValidationError.NotPositive
        else -> null
    }
}

/** A grams change; the per-unit macros follow it proportionally when the old grams are known (D119). */
internal fun MealComponentDraft.withGramsText(text: String, formatter: MealNumberFormatter): MealComponentDraft {
    val typed = parseMealNumber(text)
    return when {
        text.isBlank() -> withBasis(false, formatter).copy(gramsText = text, gramsPerUnit = null)
        typed == null || typed <= 0.0 -> copy(gramsText = text)
        else -> withGrams(typed, text, formatter)
    }
}

internal fun MealComponentDraft.withSize(size: MealSize, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = sizeGrams(size)?.takeIf { it.isFinite() && it > 0.0 }
    return grams?.let { withGrams(it, formatter.formatCount(it), formatter) } ?: this
}

private fun MealComponentDraft.withGrams(
    grams: Double,
    text: String,
    formatter: MealNumberFormatter,
): MealComponentDraft {
    val old = gramsPerUnit?.takeIf { it.isFinite() && it > 0.0 }
    val ratio = old?.let { grams / it }
    val scaled = ratio?.takeIf { it.isFinite() && grams != old }?.let { rescaled(it, grams, formatter) }
    return (scaled ?: this).copy(gramsPerUnit = grams, gramsText = text)
}

private fun MealComponentDraft.rescaled(
    ratio: Double,
    newGrams: Double,
    formatter: MealNumberFormatter,
): MealComponentDraft? {
    val carbs = carbsValue()?.let { it * ratio }
    val protein = proteinValue()?.let { it * ratio }
    val fat = fatValue()?.let { it * ratio }
    return if (listOfNotNull(carbs, protein, fat).all { it.isFinite() }) {
        val shown = copy(gramsPerUnit = newGrams)
        copy(
            carbsText = shown.shownText(carbs, carbsText, formatter),
            carbsExact = carbs,
            proteinText = shown.shownText(protein, proteinText, formatter),
            proteinExact = protein,
            fatText = shown.shownText(fat, fatText, formatter),
            fatExact = fat,
        )
    } else {
        null
    }
}

private fun MealComponentDraft.shownText(perUnit: Double?, oldText: String, formatter: MealNumberFormatter): String =
    shownMacro(perUnit, gramsLimit(), per100g)?.let { formatter.formatMacro(it) } ?: oldText
