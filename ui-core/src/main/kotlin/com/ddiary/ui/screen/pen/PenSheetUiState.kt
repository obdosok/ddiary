package com.ddiary.ui.screen.pen

import com.ddiary.diary.InjectionSiteOption
import com.ddiary.diary.PenImportWindow
import com.ddiary.domain.insulin.InsulinCatalogEntry

/** The five states of the pen sheet (docs/specs/ui/0009-nfc-pen-scan-flow.md section 2). */
sealed interface PenSheetUiState {
    data object Hidden : PenSheetUiState

    data object Reading : PenSheetUiState

    data class NewPen(
        val model: String,
        val serialTail: String,
        val doseCount: Int,
        val bolusInsulins: List<InsulinCatalogEntry>,
        val basalInsulins: List<InsulinCatalogEntry>,
        val selectedInsulinId: String?,
        val window: PenImportWindow = PenImportWindow.LAST_7_DAYS,
        val isSaving: Boolean = false,
    ) : PenSheetUiState {
        val canSave: Boolean get() = selectedInsulinId != null && !isSaving
    }

    /**
     * With no [doses] this is the Nothing new state. [alreadyInDiary] counts every skipped reading;
     * [alreadyRows] lists only those of the last 24 hours.
     */
    data class Result(
        val insulinName: String,
        val doses: List<PenDoseRow>,
        val alreadyInDiary: Int,
        val alreadyRows: List<PenAlreadyRow>,
        val site: InjectionSiteOption?,
        val actionFailed: Boolean = false,
        val isBusy: Boolean = false,
    ) : PenSheetUiState

    data class Error(val error: PenSheetError) : PenSheetUiState
}
