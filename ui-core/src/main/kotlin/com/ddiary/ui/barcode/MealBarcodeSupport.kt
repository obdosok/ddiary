package com.ddiary.ui.barcode

import com.ddiary.diary.BarcodeFoodLookup

/** Barcode collaborators of the meal form; absent while a build has no barcode wiring (T04.34). */
class MealBarcodeSupport(
    val scanner: BarcodeScanner,
    val lookup: BarcodeFoodLookup,
    val note: BarcodeNoteStore,
)
