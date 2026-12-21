package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.GRAMS_TOLERANCE
import kotlin.math.min
import kotlin.math.round

private const val SHARE_SCALE = 1_000_000.0

internal fun MealComponentDraft.sugarsEmpty(): Boolean = sugarsExact == null && sugarsText.isBlank()

/** The exact per-unit sugars behind the field, whichever basis it is typed in; null when empty or not a number. */
internal fun MealComponentDraft.sugarsValue(): Double? = perUnitMacro(sugarsExact, sugarsText)

/** Empty is unknown and valid; a value above the carbs on the same basis is the only new rule (UI spec 0003). */
internal fun MealComponentDraft.sugarsError(): MealValidationError? {
    val sugars = sugarsValue()
    val carbs = carbsValue()?.takeIf { it.isFinite() && it >= 0.0 }
    return when {
        sugarsEmpty() -> null
        sugars == null -> MealValidationError.NotANumber
        sugars < 0.0 -> MealValidationError.Negative
        carbs != null && sugars > carbs + GRAMS_TOLERANCE -> MealValidationError.SugarsAboveCarbs
        else -> null
    }
}

/**
 * The saved share, sugars ÷ carbs; unknown when the field is empty, invalid or the carbs are 0. The six-decimal
 * rounding keeps a share that went through the field and back from drifting by a binary-fraction digit.
 */
internal fun MealComponentDraft.sugarsShareOrNull(): Double? {
    val sugars = sugarsValue()?.takeIf { sugarsError() == null }
    val carbs = carbsValue()?.takeIf { it > 0.0 }
    return if (sugars == null || carbs == null) null else round(min(1.0, sugars / carbs) * SHARE_SCALE) / SHARE_SCALE
}

/** Pre-fills the field from a pick's share and its per-unit carbs; an unknown share leaves it empty. */
internal fun MealComponentDraft.withSugarsShare(share: Double?, formatter: MealNumberFormatter): MealComponentDraft {
    val sugars = share?.let { s -> carbsExact?.let { s * it } }
    return if (sugars == null) this else copy(sugarsText = formatter.formatMacro(sugars), sugarsExact = sugars)
}

/** This component's sugars with the whole-meal factor, or null while unknown. */
internal fun MealFormUiState.componentSugars(key: Long): Double? {
    val share = components.firstOrNull { it.key == key }?.sugarsShareOrNull() ?: return null
    return componentCarbs(key)?.let { it * share }
}
