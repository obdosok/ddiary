package com.ddiary.ui.barcode

/** Remembers that the one-time "the barcode is sent to Open Food Facts" note was shown (T04.34). */
interface BarcodeNoteStore {
    suspend fun wasShown(): Boolean

    suspend fun markShown()
}
