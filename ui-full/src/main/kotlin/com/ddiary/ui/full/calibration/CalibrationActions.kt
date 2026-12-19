package com.ddiary.ui.full.calibration

data class CalibrationActions(
    val onUseChanged: (recordId: String, use: Boolean) -> Unit = { _, _ -> },
    val onOpenFingerstick: (recordId: String) -> Unit = {},
    val onSettingChanged: (enabled: Boolean) -> Unit = {},
    val onOffConfirm: () -> Unit = {},
    val onOffDismiss: () -> Unit = {},
)
