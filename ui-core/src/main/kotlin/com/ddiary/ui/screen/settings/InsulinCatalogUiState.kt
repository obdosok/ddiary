package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.InsulinCatalogEntry

/** Immutable state of the insulin catalog screen: two groups in catalog order, hidden rows omitted. */
data class InsulinCatalogUiState(
    val bolus: List<InsulinCatalogEntry> = emptyList(),
    val basal: List<InsulinCatalogEntry> = emptyList(),
)
