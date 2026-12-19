package com.ddiary.ui.full.cgm

data class DirectCgmUiState(
    val model: DirectCgmModel = DirectCgmModel(),
    val scan: ScanProgress = ScanProgress.Idle,
    val error: DirectCgmError? = null,
    val dialog: DirectCgmDialog? = null,
)
