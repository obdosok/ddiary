package com.ddiary.ui.screen.settings

import com.ddiary.domain.insulin.InsulinCategory

/** Immutable state of the insulin add/edit form, including its open dialogs (UI spec 0005). */
data class InsulinEditUiState(
    val editingId: String? = null,
    val isLoading: Boolean = false,
    val name: String = "",
    val category: InsulinCategory? = null,
    val onset: String = "",
    val peak: String = "",
    val duration: String = "",
    val openingName: String = "",
    val openingCategory: InsulinCategory? = null,
    val openingOnset: String = "",
    val openingPeak: String = "",
    val openingDuration: String = "",
    val nameError: NameError? = null,
    val typeRequired: Boolean = false,
    val typeLocked: Boolean = false,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val hideDialogVisible: Boolean = false,
    val discardDialogVisible: Boolean = false,
) {
    val isEditing: Boolean get() = editingId != null

    val isDirty: Boolean
        get() = name != openingName ||
            category != openingCategory ||
            onset != openingOnset ||
            peak != openingPeak ||
            duration != openingDuration

    /** Inline name errors of the insulin add/edit form (UI spec 0005). */
    enum class NameError { REQUIRED, TOO_LONG, TAKEN }
}
