package com.ddiary.diary

import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.Macronutrients

internal const val FOOD_PRODUCT_NAME_MAX_LENGTH = 120
private const val MAX_GRAMS_PER_100G = 100.0
private const val SUM_TOLERANCE = 1e-9
private const val SUGARS_OVER_CARBS_TOLERANCE = 0.5

/**
 * A provider product as read at the boundary, before the shared rules of spec 0004 section 10 run.
 * Adapters and the fake both end in [toLookupResult], so they cannot drift apart.
 */
data class RawFoodProduct(
    val name: String?,
    val brand: String?,
    val carbsGrams: Double?,
    val proteinGrams: Double?,
    val fatGrams: Double?,
    val servingSizeGrams: Double?,
    val provider: String,
    val sugarsGrams: Double? = null,
) {
    fun toLookupResult(barcode: Barcode): BarcodeLookupResult {
        val carbs = carbsGrams
        val protein = proteinGrams
        val fat = fatGrams
        val present = listOfNotNull(carbs, protein, fat)
        val badValue = present.any { !it.isFinite() || it < 0.0 }
        val invalidValue = badValue || present.sum() > MAX_GRAMS_PER_100G + SUM_TOLERANCE
        val cleanBrand = brand?.let(::sanitizeProductText).orEmpty()
        val cleanName = name?.let(::sanitizeProductText).orEmpty().ifEmpty { cleanBrand }
        return when {
            invalidValue -> BarcodeLookupResult.Error(DomainError.Validation(DomainError.Field.MEAL_COMPONENTS))
            cleanName.isEmpty() || carbs == null || protein == null || fat == null -> BarcodeLookupResult.Incomplete
            else -> BarcodeLookupResult.Found(
                FoodProduct(
                    barcode = barcode,
                    name = cleanName,
                    brand = cleanBrand.ifEmpty { null },
                    per100g = Macronutrients(carbs, protein, fat),
                    servingSizeGrams = servingSizeGrams?.takeIf { it.isFinite() && it > 0.0 },
                    provider = provider,
                    sugarsPer100g = sugarsWithin(carbs),
                ),
            )
        }
    }
}

/** Sugars never block a product: bad or clearly above the carbs is unknown, just above is capped at the carbs. */
private fun RawFoodProduct.sugarsWithin(carbs: Double): Double? {
    val sugars = sugarsGrams?.takeIf { it.isFinite() && it >= 0.0 }
    return when {
        sugars == null -> null
        sugars <= carbs -> sugars
        sugars - carbs <= SUGARS_OVER_CARBS_TOLERANCE -> carbs
        else -> null
    }
}

/** Trims, drops control and bidirectional-override characters, and caps the length; the result stays plain text. */
internal fun sanitizeProductText(raw: String): String {
    val cleaned = raw.filterNot { it.isISOControl() || it in BIDI_CONTROLS }.trim()
    val capped = cleaned.take(FOOD_PRODUCT_NAME_MAX_LENGTH)
    return (if (capped.lastOrNull()?.isHighSurrogate() == true) capped.dropLast(1) else capped).trim()
}

private val BIDI_CONTROLS: Set<Char> =
    setOf('\u061C', '\u200E', '\u200F') + ('\u202A'..'\u202E') + ('\u2066'..'\u2069')
