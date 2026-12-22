package com.ddiary.ui.full.model

/** What the screen and its dialogs call; the route binds these to the state holder. */
data class ModelParametersActions(
    val onRetry: () -> Unit = {},
    val onWeightClick: () -> Unit = {},
    val onIsfClick: () -> Unit = {},
    val onCarbFactorClick: () -> Unit = {},
    val onEmptyingClick: (EmptyingKind) -> Unit = {},
    val onTimingClick: (String) -> Unit = {},
    val onTextChanged: (String) -> Unit = {},
    val onDurationChanged: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onClearOrUseDefault: () -> Unit = {},
    val onCancel: () -> Unit = {},
)
