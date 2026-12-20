package com.ddiary.ui.screen.settings

data class HealthConnectSourceUiState(
    val row: HealthConnectRowState = HealthConnectRowState.Checking,
    val isSyncing: Boolean = false,
    val nowMs: Long = 0L,
)
