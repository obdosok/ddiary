package com.ddiary.ui.barcode

sealed interface BarcodeScanResult {
    /** The scanned [text]; its toString hides it, so the barcode cannot reach a log through a template. */
    class Scanned(val text: String) : BarcodeScanResult {
        override fun toString(): String = "Scanned"
    }

    data object Cancelled : BarcodeScanResult

    /** The scanner failed to start or read; [cause] is logged redacted by the caller. */
    class Failed(val cause: Throwable) : BarcodeScanResult {
        override fun toString(): String = "Failed"
    }
}
