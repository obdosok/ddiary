package com.ddiary.diary

import com.ddiary.domain.DomainError

sealed interface BarcodeLookupResult {
    data class Found(val product: FoodProduct) : BarcodeLookupResult

    /** The product lacks one of the three macros; it is never filled with `0 g`. */
    data object Incomplete : BarcodeLookupResult

    data object NotFound : BarcodeLookupResult

    data class Error(val error: DomainError) : BarcodeLookupResult
}
