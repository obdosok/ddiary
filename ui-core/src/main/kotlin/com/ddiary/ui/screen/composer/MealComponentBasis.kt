package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.NaturalUnit

private const val GRAMS_PER_100 = 100.0

/** The exact per-unit value behind a macro field, whichever basis the field is typed in. */
internal fun MealComponentDraft.perUnitMacro(exact: Double?, text: String): Double? {
    val typed = if (exact != null) null else parseMealNumber(text)
    return when {
        exact != null -> exact
        typed == null -> null
        per100g -> gramsLimit()?.let { typed * it / GRAMS_PER_100 }
        else -> typed
    }
}

/** Switches the macro basis; per-unit exact values are kept, so a round trip returns the original numbers. */
internal fun MealComponentDraft.withBasis(per100: Boolean, formatter: MealNumberFormatter): MealComponentDraft {
    val grams = gramsLimit()
    return if (per100 == per100g || (per100 && grams == null)) {
        this
    } else {
        val carbs = macroInBasis(carbsValue(), carbsText, grams, per100, formatter)
        val protein = macroInBasis(proteinValue(), proteinText, grams, per100, formatter)
        val fat = macroInBasis(fatValue(), fatText, grams, per100, formatter)
        val sugars = macroInBasis(sugarsValue(), sugarsText, grams, per100, formatter)
        copy(
            per100g = per100,
            carbsText = carbs.first,
            carbsExact = carbs.second,
            proteinText = protein.first,
            proteinExact = protein.second,
            fatText = fat.first,
            fatExact = fat.second,
            sugarsText = sugars.first,
            sugarsExact = sugars.second,
        ).anchoredNow()
    }
}

/** D167: a gram component starts on the per-100 g basis; counted units keep per 1 unit. Stored values stay per unit. */
internal fun MealComponentDraft.withStartingBasis(formatter: MealNumberFormatter): MealComponentDraft =
    if (unit == NaturalUnit.G) withBasis(true, formatter) else this

internal fun shownMacro(perUnit: Double?, grams: Double?, per100: Boolean): Double? {
    val shown = if (per100 && grams != null) perUnit?.let { it / grams * GRAMS_PER_100 } else perUnit
    return shown?.takeIf { it.isFinite() && perUnit?.isFinite() == true }
}

private fun macroInBasis(
    perUnit: Double?,
    oldText: String,
    grams: Double?,
    per100: Boolean,
    formatter: MealNumberFormatter,
): Pair<String, Double?> {
    val shown = shownMacro(perUnit, grams, per100)
    return if (shown != null) formatter.formatMacro(shown) to perUnit else oldText to null
}
