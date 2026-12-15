package com.ddiary.ui.screen.composer

import com.ddiary.diary.InjectionSiteOption
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory

/**
 * Immutable state of the Insulin form inside the composer sheet; it holds only Kotlin/domain
 * values (docs/specs/ui/0002-manual-insulin-logging.md, docs/specs/ui/0006-ui-core.md).
 */
data class InsulinFormUiState(
    val doseText: String = "",
    val validationError: InsulinValidationError? = null,
    val category: InsulinCategory = InsulinCategory.BOLUS,
    val insulinId: String? = null,
    val insulinsOfCategory: List<InsulinCatalogEntry> = emptyList(),
    val customSites: List<InjectionSiteOption> = emptyList(),
    val site: InjectionSite? = null,
    val side: InjectionSide? = null,
    val isAirShot: Boolean = false,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val pickerVisible: Boolean = false,
    val pendingDuplicate: InsulinDuplicatePrompt? = null,
    val opening: InsulinFormOpening = InsulinFormOpening(),
)

/**
 * True when any field differs from the values the sheet opened with, so closing must ask before
 * writing nothing (docs/specs/ui/0013-home-and-app-shell.md section 4).
 */
internal fun InsulinFormUiState.differsFromOpening(): Boolean =
    doseText != opening.doseText ||
        site != opening.site ||
        side != opening.side ||
        category != opening.category ||
        insulinId != opening.insulinId ||
        isAirShot != opening.isAirShot
