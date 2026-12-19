package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.diary.FoodProduct
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.barcode.BarcodeScanResult
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val BARCODE_SCAN_FAILED = LogEventCode("ui.barcode_scan_failed")
private val BARCODE_LOOKUP_FAILED = LogEventCode("ui.barcode_lookup_failed")

private const val PER_100_G = 100.0
private const val SHOWN_TEXT_LIMIT = 20

/** The barcode button is offered where the app wired the barcode collaborators and a row can work (T04.34). */
internal val MealFormController.barcodeWired: Boolean get() = environment.barcode != null

internal val MealFormController.scanAvailable: Boolean get() = environment.barcode?.scanner?.available == true

fun MealFormController.onLabelSheetOpened() = edit { it.copy(barcode = MealBarcodeState(sheetOpen = true)) }

fun MealFormController.onLabelSheetDismissed() {
    stopBarcode()
    store.updateMeal { it.copy(barcode = MealBarcodeState()) }
}

/** What the scan and lookup came to; a found product leaves the sheet, a missing one is named in it. */
private sealed interface BarcodeStep {
    data object Idle : BarcodeStep

    data class Missing(val shown: String) : BarcodeStep

    data class Found(val component: MealComponent) : BarcodeStep
}

/**
 * "Scan barcode": the scanner returns the value, Open Food Facts is asked for that value only, and a found product
 * becomes one `barcode` component (UI spec 0003 section 9). Every failure keeps the form values.
 */
fun MealFormController.onBarcodeScanClicked() {
    val support = environment.barcode?.takeIf { it.scanner.available } ?: return
    val state = store.current().meal
    if (state.barcode.busy || state.saveBlocked() || !editable()) return
    stopBarcode()
    val token = ++barcodeToken
    val startSession = session
    val startEpoch = closeEpoch
    store.updateMeal { it.copy(barcode = it.barcode.copy(busy = true, notFound = null)) }
    barcodeJob = environment.scope.launch {
        val outcome = runCatching { scanAndLookup(support, token) }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || failure is Error) throw failure
        failure?.let { logBarcodeFailure(BARCODE_LOOKUP_FAILED, it) }
        if (token == barcodeToken && startSession == session && startEpoch == closeEpoch) {
            val step = outcome.getOrNull() ?: BarcodeStep.Idle
            val key = if (step is BarcodeStep.Found) nextKey++ else 0L
            store.updateMeal { it.withBarcodeStep(step, key, environment.formatter) }
        }
    }
}

private suspend fun MealFormController.scanAndLookup(support: MealBarcodeSupport, token: Long): BarcodeStep =
    when (val scan = support.scanner.scan()) {
        BarcodeScanResult.Cancelled -> BarcodeStep.Idle
        is BarcodeScanResult.Failed -> {
            logBarcodeFailure(BARCODE_SCAN_FAILED, scan.cause)
            BarcodeStep.Idle
        }
        is BarcodeScanResult.Scanned -> lookupScanned(support, scan.text.trim(), token)
    }

private suspend fun MealFormController.lookupScanned(
    support: MealBarcodeSupport,
    text: String,
    token: Long,
): BarcodeStep {
    val barcode = Barcode.parseOrNull(text) ?: return BarcodeStep.Missing(text.take(SHOWN_TEXT_LIMIT))
    if (!support.note.wasShown()) {
        if (token == barcodeToken) store.updateMeal { it.copy(barcode = it.barcode.copy(noteVisible = true)) }
        support.note.markShown()
    }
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

/** One `g` component: the per-100 g macros as per-gram values and the count 100, so the user sets the weight eaten. */
private fun FoodProduct.toComponent(): MealComponent = MealComponent(
    name = name.ifBlank { brand.orEmpty() },
    naturalUnit = NaturalUnit.G,
    unitCount = PER_100_G,
    macrosPerUnit = Macronutrients(
        carbsGrams = per100g.carbsGrams / PER_100_G,
        proteinGrams = per100g.proteinGrams / PER_100_G,
        fatGrams = per100g.fatGrams / PER_100_G,
    ),
    macroSource = MacroSource.BARCODE,
)

private fun MealFormUiState.withBarcodeStep(
    step: BarcodeStep,
    key: Long,
    formatter: MealNumberFormatter,
): MealFormUiState = when (step) {
    is BarcodeStep.Found -> copy(
        components = components + step.component.toDraft(key, formatter),
        expandedKey = key,
        noComponentsError = false,
        saveErrorVisible = false,
        barcode = MealBarcodeState(),
    )
    is BarcodeStep.Missing -> copy(barcode = barcode.copy(busy = false, notFound = step.shown))
    BarcodeStep.Idle -> copy(barcode = barcode.copy(busy = false))
}

/** Stops a scan or lookup; a late result is dropped (UI spec 0003 section 9). */
internal fun MealFormController.stopBarcode() {
    barcodeJob?.cancel()
    barcodeJob = null
    barcodeToken += 1
}

private fun MealFormController.logBarcodeFailure(code: LogEventCode, failure: Throwable) {
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = code,
        traceId = TraceId(environment.idGenerator.nextId()),
        failure = failure,
    )
}
