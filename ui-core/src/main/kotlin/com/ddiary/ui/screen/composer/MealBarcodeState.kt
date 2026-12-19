package com.ddiary.ui.screen.composer

/** The Label sheet of the meal form (UI spec 0003 section 9); closed and idle until the barcode button is tapped. */
data class MealBarcodeState(
    val sheetOpen: Boolean = false,
    /** A scan or lookup runs: the rows are disabled. */
    val busy: Boolean = false,
    /** The one-time "the barcode is sent to Open Food Facts" note is shown. */
    val noteVisible: Boolean = false,
    /** The barcode of a lookup that found nothing usable; the sheet says so and offers the photo row. */
    val notFound: String? = null,
)
