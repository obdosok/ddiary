package com.ddiary.ui.barcode

/** The barcode scan behind the Label sheet (T04.34): one scan returns the value only, and no camera permission. */
interface BarcodeScanner {
    /** False where the scanner cannot run (no Play services): the "Scan barcode" row is then absent. */
    val available: Boolean

    /** Never throws except for cancellation; a closed scanner is [BarcodeScanResult.Cancelled]. */
    suspend fun scan(): BarcodeScanResult
}
