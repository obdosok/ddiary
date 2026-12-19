package com.ddiary.ui.screen.composer

import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeFoodLookup
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.diary.FoodProduct
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.ui.barcode.BarcodeNoteStore
import com.ddiary.ui.barcode.BarcodeScanResult
import com.ddiary.ui.barcode.BarcodeScanner
import com.ddiary.ui.barcode.MealBarcodeSupport
import kotlinx.coroutines.CompletableDeferred

internal const val COLA_BARCODE = "5449000000996"

internal fun cola() = FoodProduct(
    barcode = Barcode(COLA_BARCODE),
    name = "Cola",
    brand = "Fizz",
    per100g = Macronutrients(carbsGrams = 10.6, proteinGrams = 0.0, fatGrams = 0.0),
    servingSizeGrams = null,
    provider = "openfoodfacts",
)

internal class FakeBarcodeScanner(override var available: Boolean = true) : BarcodeScanner {
    var next: BarcodeScanResult = BarcodeScanResult.Scanned(COLA_BARCODE)
    var scans = 0
    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null

    override suspend fun scan(): BarcodeScanResult {
        scans++
        gate?.await()
        failure?.let { throw it }
        return next
    }
}

/** The ui-core twin of `:diary`'s `FakeBarcodeFoodLookup`, which a test source set cannot share across modules. */
internal class FakeBarcodeLookup : BarcodeFoodLookup {
    val requested = mutableListOf<Barcode>()
    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null
    var result: BarcodeLookupResult = BarcodeLookupResult.Found(cola())

    override suspend fun lookup(barcode: Barcode): BarcodeLookupResult {
        requested += barcode
        gate?.await()
        failure?.let { throw it }
        return result
    }
}

internal class FakeBarcodeNoteStore(var shown: Boolean = false) : BarcodeNoteStore {
    var marked = 0

    override suspend fun wasShown(): Boolean = shown

    override suspend fun markShown() {
        shown = true
        marked++
    }
}

internal fun MealControllerHarness.withBarcode(support: MealBarcodeSupport): MealControllerHarness =
    MealControllerHarness(
        controller = MealFormController(store, controller.environment.copy(barcode = support)),
        store = store,
        mealRepository = mealRepository,
        logger = logger,
        clock = clock,
        favouriteRepository = favouriteRepository,
    )
