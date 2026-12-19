package com.ddiary.app.store

import android.content.Context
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
    lookup = OpenFoodFactsLookup(OpenFoodFactsConfig(), HttpClient(Android)),
    note = SharedPreferencesBarcodeNoteStore(context),
)
