package com.ddiary.ui.screen.settings

/** Immutable state of the injection site add/rename form, including its open dialogs (UI spec 0005). */
data class SiteEditUiState(
    val editingId: String? = null,
    val isLoading: Boolean = false,
    val name: String = "",
    val openingName: String = "",
    val nameError: NameError? = null,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val hideDialogVisible: Boolean = false,
    val discardDialogVisible: Boolean = false,
) {
    val isEditing: Boolean get() = editingId != null

    val isDirty: Boolean get() = name != openingName

    /** Inline name errors of the site add/rename form (UI spec 0005). */
    enum class NameError { REQUIRED, TOO_LONG, TAKEN }
}
