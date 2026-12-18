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

/** A grams change; the per-unit macros follow it relative to the grams they were entered for (D119, D185). */
internal fun MealComponentDraft.withGramsText(text: String, formatter: MealNumberFormatter): MealComponentDraft {
    val typed = parseMealNumber(text)
    return when {
        text.isBlank() || typed == null || typed <= 0.0 ->
            withBasis(false, formatter).copy(macroAnchor = macroAnchor)
                .withAnchorMacros(null, formatter).copy(gramsText = text, gramsPerUnit = null)
        else -> withGrams(typed, text, formatter)
    }
}

internal fun MealComponentDraft.withSize(size: MealSize, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = sizeGrams(size)?.takeIf { it.isFinite() && it > 0.0 }
    return grams?.let { withGrams(it, formatter.formatCount(it), formatter) } ?: this
}

/** The grams and per-unit macros the macros refer to; none for unit g or unknown grams (D185). */
internal fun MealComponentDraft.anchoredNow(): MealComponentDraft {
    val grams = gramsPerUnit?.takeIf { showsGrams() && it.isFinite() && it > 0.0 }
    return copy(
        macroAnchor = grams?.let { MacroAnchor(it, carbsValue(), proteinValue(), fatValue()) },
    )
}

private fun MealComponentDraft.withGrams(
    grams: Double,
    text: String,
    formatter: MealNumberFormatter,
): MealComponentDraft {
    val anchor = macroAnchor
    val ratio = anchor?.let { grams / it.grams }
    val scaled = if (anchor != null && ratio != null && ratio.isFinite()) {
        withAnchorMacros(ratio, formatter, grams)
    } else {
        null
    }
    return (scaled ?: this).copy(gramsPerUnit = grams, gramsText = text)
}

private fun MealComponentDraft.withAnchorMacros(
    ratio: Double?,
    formatter: MealNumberFormatter,
    newGrams: Double? = null,
): MealComponentDraft {
    val anchor = macroAnchor ?: return this
    val factor = ratio ?: 1.0
    val carbs = anchor.carbs?.let { it * factor }
    val protein = anchor.protein?.let { it * factor }
    val fat = anchor.fat?.let { it * factor }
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
        this
    }
}

private fun MealComponentDraft.shownText(perUnit: Double?, oldText: String, formatter: MealNumberFormatter): String =
    shownMacro(perUnit, gramsLimit(), per100g)?.let { formatter.formatMacro(it) } ?: oldText
