package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.TraceId
import com.ddiary.domain.meal.MealComponent
import com.ddiary.ui.barcode.BarcodeScanResult
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.screen.manualglucose.logManualGlucoseFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

private val BARCODE_SCAN_FAILED = LogEventCode("ui.barcode_scan_failed")


/** The barcode button is offered where the app wired the barcode collaborators and a row can work (T04.34). */
internal val MealFormController.barcodeWired: Boolean get() = environment.barcode != null

internal val MealFormController.scanAvailable: Boolean get() = environment.barcode?.scanner?.available == true

/** The one-time note is on screen from the moment the sheet opens, before any row can send a barcode anywhere. */
fun MealFormController.onLabelSheetOpened() {
    edit { it.copy(barcode = MealBarcodeState(sheetOpen = true)) }
    val note = environment.barcode?.note ?: return
    val startSession = session
    environment.scope.launch {
        val shown = note.wasShown()
        if (startSession == session) {
            store.updateMeal { meal ->
                if (meal.barcode.sheetOpen) meal.copy(barcode = meal.barcode.copy(noteVisible = !shown)) else meal
            }
        }
    }
}

fun MealFormController.onLabelSheetDismissed() {
    stopBarcode()
    store.updateMeal { it.copy(barcode = MealBarcodeState()) }
}

/** What the scan and lookup came to; a found product leaves the sheet, a missing one is named in it. */
internal sealed interface BarcodeStep {
    data object Idle : BarcodeStep

    data class Missing(val shown: String) : BarcodeStep

    /** The scanned text is no EAN/UPC; nothing was sent. */
    data object Unreadable : BarcodeStep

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
    store.updateMeal { it.copy(barcode = it.barcode.copy(busy = true, notFound = null, unreadable = false)) }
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
    when (val scan = scanOrFailure(support)) {
        null -> BarcodeStep.Idle
        BarcodeScanResult.Cancelled -> BarcodeStep.Idle
        is BarcodeScanResult.Failed -> {
            logBarcodeFailure(BARCODE_SCAN_FAILED, scan.cause)
            BarcodeStep.Idle
        }
        is BarcodeScanResult.Scanned -> lookupScanned(support, scan.text.trim(), token)
    }

private suspend fun MealFormController.scanOrFailure(support: MealBarcodeSupport): BarcodeScanResult? {
    val outcome = runCatching { support.scanner.scan() }
    val failure = outcome.exceptionOrNull()
    if (failure is CancellationException || failure is Error) throw failure
    failure?.let { logBarcodeFailure(BARCODE_SCAN_FAILED, it) }
    return outcome.getOrNull()
}

private fun MealFormUiState.withBarcodeStep(
    step: BarcodeStep,
    key: Long,
    formatter: MealNumberFormatter,
): MealFormUiState = when (step) {
    is BarcodeStep.Found -> copy(
        components = components + step.component.toDraft(key, formatter).withStartingBasis(formatter),
        expandedKey = key,
        noComponentsError = false,
        saveErrorVisible = false,
        barcode = MealBarcodeState(),
    )
    is BarcodeStep.Missing -> copy(barcode = barcode.copy(busy = false, notFound = step.shown))
    BarcodeStep.Unreadable -> copy(barcode = barcode.copy(busy = false, unreadable = true))
    BarcodeStep.Idle -> copy(barcode = barcode.copy(busy = false))
}

/** Stops a scan or lookup; a late result is dropped (UI spec 0003 section 9). */
internal fun MealFormController.stopBarcode() {
    barcodeJob?.cancel()
    barcodeJob = null
    barcodeToken += 1
}

internal fun MealFormController.logBarcodeFailure(code: LogEventCode, failure: Throwable) {
    logManualGlucoseFailure(
        logger = environment.logger,
        utcEpochMs = environment.time.nowUtcEpochMs(),
        eventCode = code,
        traceId = TraceId(environment.idGenerator.nextId()),
        failure = failure,
    )
}
