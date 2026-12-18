package com.ddiary.diary

/** Looks a packaged food up by barcode (spec 0004 section 10). Implementations let cancellation propagate. */
interface BarcodeFoodLookup {
    suspend fun lookup(barcode: Barcode): BarcodeLookupResult
}
