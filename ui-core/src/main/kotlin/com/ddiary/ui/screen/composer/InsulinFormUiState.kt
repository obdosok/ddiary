package com.ddiary.ui.screen.composer

import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory

/**
 * Immutable state of the Insulin form inside the composer sheet; it holds only Kotlin/domain
 * values (docs/specs/ui/0002-manual-insulin-logging.md, docs/specs/0006-ui-core.md).
 */
data class InsulinFormUiState(
    val doseText: String = "",
    val validationError: InsulinValidationError? = null,
    val category: InsulinCategory = InsulinCategory.BOLUS,
    val insulinId: String? = null,
    val insulinsOfCategory: List<InsulinCatalogEntry> = emptyList(),
    val site: InjectionSite? = null,
    val side: InjectionSide? = null,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val pickerVisible: Boolean = false,
    val pendingDuplicate: InsulinDuplicatePrompt? = null,
)
