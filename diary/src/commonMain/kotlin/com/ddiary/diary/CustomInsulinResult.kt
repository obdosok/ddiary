package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCatalogEntry

/**
 * Outcome of the custom-insulin write use cases: the saved or hidden entry, or a validation
 * rejection shown inline by the catalog form (UI spec 0005; D130).
 */
sealed interface CustomInsulinResult {
    data class Saved(val entry: InsulinCatalogEntry) : CustomInsulinResult

    data class Hidden(val entry: InsulinCatalogEntry) : CustomInsulinResult

    data object NameRequired : CustomInsulinResult

    data object NameTooLong : CustomInsulinResult

    data object NameTaken : CustomInsulinResult

    data object CategoryRequired : CustomInsulinResult

    data object TypeLocked : CustomInsulinResult

    data object NotCustom : CustomInsulinResult
}
