package com.ddiary.ui.screen.home

/** Immutable Home state; only Kotlin/domain values so the state holder stays JVM-testable. */
data class HomeUiState(
    val isLoading: Boolean,
    val latestReading: HomeHeaderReading?,
    val tiles: HomeTilesUi,
    val basalReminder: BasalReminderUi?,
    val latestRecords: List<HomeRecordRow>,
    val loadError: Boolean,
)
