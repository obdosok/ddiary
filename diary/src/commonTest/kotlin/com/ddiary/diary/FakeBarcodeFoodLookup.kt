package com.ddiary.diary

import com.ddiary.domain.DomainError

/** Offline double: raw products pass through the same [RawFoodProduct.toLookupResult] rules as the real adapter. */
class FakeBarcodeFoodLookup(
    private val products: Map<Barcode, RawFoodProduct> = emptyMap(),
    private val failure: DomainError? = null,
) : BarcodeFoodLookup {
    val requested = mutableListOf<Barcode>()

    override suspend fun lookup(barcode: Barcode): BarcodeLookupResult {
        requested += barcode
        failure?.let { return BarcodeLookupResult.Error(it) }
        return products[barcode]?.toLookupResult(barcode) ?: BarcodeLookupResult.NotFound
    }
}
