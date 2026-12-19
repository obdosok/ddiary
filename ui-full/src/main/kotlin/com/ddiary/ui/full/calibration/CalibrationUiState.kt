package com.ddiary.ui.full.calibration

data class CalibrationUiState(
    val model: CalibrationModel = CalibrationModel(),
    /** Record ids whose switch change is being applied. */
    val updating: Set<String> = emptySet(),
    val offDialog: Boolean = false,
)
