package com.ddiary.ui.screen.history

/** Callbacks History forwards to its state holder. */
data class HistoryActions(
    val onRetryLoad: () -> Unit,
    val onLoadEarlier: () -> Unit,
    val onSearchQueryChanged: (String) -> Unit,
)
