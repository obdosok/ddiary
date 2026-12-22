package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.diary.FoodProduct
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.barcode.MealBarcodeSupport
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.min

internal val BARCODE_LOOKUP_FAILED = LogEventCode("ui.barcode_lookup_failed")

private const val PER_100_G = 100.0

/** True when the user has seen the one-time note, so the barcode may be sent; a stale scan sends nothing. */
private suspend fun MealFormController.noteSeenOrShown(support: MealBarcodeSupport, token: Long): Boolean {
    if (support.note.wasShown()) return true
    val visible = store.current().meal.barcode.noteVisible
    if (token == barcodeToken) {
        if (visible) {
            support.note.markShown()
        } else {
            // The scan beat the read of the flag: show the note now and send nothing.
            store.updateMeal { it.copy(barcode = it.barcode.copy(noteVisible = true)) }
        }
    }
    return visible && token == barcodeToken
}

internal suspend fun MealFormController.lookupScanned(
    support: MealBarcodeSupport,
    text: String,
    token: Long,
): BarcodeStep {
    val barcode = Barcode.parseOrNull(text)
    return when {
        barcode == null -> BarcodeStep.Unreadable
        !noteSeenOrShown(support, token) -> BarcodeStep.Idle
        else -> lookupFood(support, barcode)
    }
}

private suspend fun MealFormController.lookupFood(support: MealBarcodeSupport, barcode: Barcode): BarcodeStep {
    val outcome = runCatching {
        when (val result = support.lookup.lookup(barcode)) {
            is BarcodeLookupResult.Found -> BarcodeStep.Found(result.product.toComponent())
            BarcodeLookupResult.Incomplete, BarcodeLookupResult.NotFound -> BarcodeStep.Missing(barcode.value)
            is BarcodeLookupResult.Error -> throw result.error
        }
    }
    val failure = outcome.exceptionOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    failure?.let { logBarcodeFailure(BARCODE_LOOKUP_FAILED, it) }
    return outcome.getOrNull() ?: BarcodeStep.Missing(barcode.value)
}

/**
 * One `g` component: the per-100 g macros as per-gram values; the count is the package serving when known, else 100
 * (journal D192).
 */
private fun FoodProduct.toComponent(): MealComponent = MealComponent(
    name = name.ifBlank { brand.orEmpty() },
    naturalUnit = NaturalUnit.G,
    unitCount = servingSizeGrams?.takeIf { it.isFinite() && it > 0.0 } ?: PER_100_G,
    macrosPerUnit = Macronutrients(
        carbsGrams = per100g.carbsGrams / PER_100_G,
        proteinGrams = per100g.proteinGrams / PER_100_G,
        fatGrams = per100g.fatGrams / PER_100_G,
    ),
    sugarsShare = sugarsPer100g?.takeIf { per100g.carbsGrams > 0.0 }?.let { min(1.0, it / per100g.carbsGrams) },
    macroSource = MacroSource.BARCODE,
)

