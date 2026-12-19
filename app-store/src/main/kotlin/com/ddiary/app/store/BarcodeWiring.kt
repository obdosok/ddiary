package com.ddiary.app.store

import android.content.Context
import com.ddiary.diary.Barcode
import com.ddiary.diary.BarcodeFoodLookup
import com.ddiary.diary.BarcodeLookupResult
import com.ddiary.food.openfoodfacts.OpenFoodFactsConfig
import com.ddiary.food.openfoodfacts.OpenFoodFactsLookup
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.barcode.SharedPreferencesBarcodeNoteStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android

/**
 * The barcode feature of the meal form (T04.34): the Play services scanner, the Open Food Facts lookup over the Ktor
 * Android engine, and the flag of the one-time note. Nothing but the barcode value reaches Open Food Facts.
 */
internal fun mealBarcodeSupport(context: Context): MealBarcodeSupport = MealBarcodeSupport(
    scanner = GmsBarcodeScannerAdapter(context),
    lookup = LazyOpenFoodFactsLookup(),
    note = SharedPreferencesBarcodeNoteStore(context),
)

/** Builds the Ktor client on the first lookup, so an app start that never scans does not create it. */
private class LazyOpenFoodFactsLookup : BarcodeFoodLookup {
    private val delegate by lazy { OpenFoodFactsLookup(OpenFoodFactsConfig(), HttpClient(Android)) }

    override suspend fun lookup(barcode: Barcode): BarcodeLookupResult = delegate.lookup(barcode)
}
