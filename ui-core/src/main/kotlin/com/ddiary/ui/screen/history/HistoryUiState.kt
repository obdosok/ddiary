package com.ddiary.ui.screen.history

/** Immutable History state; only Kotlin/domain values so the state holder stays JVM-testable. */
data class HistoryUiState(
    val isLoading: Boolean = true,
    val days: List<HistoryDayUi> = emptyList(),
    val hasMore: Boolean = false,
    val isLoadingEarlier: Boolean = false,
    val loadError: Boolean = false,
    val searchQuery: String = "",
    val hasAirShots: Boolean = false,
    val showAirShots: Boolean = false,
)
