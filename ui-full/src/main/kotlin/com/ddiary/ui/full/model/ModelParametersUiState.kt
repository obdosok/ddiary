package com.ddiary.ui.full.model

/** [model] is null until the first snapshot arrives; [loadFailed] shows Retry. */
data class ModelParametersUiState(
    val model: ModelParametersModel? = null,
    val loadFailed: Boolean = false,
    val dialog: ModelDialogState? = null,
)
