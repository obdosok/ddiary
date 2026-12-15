package com.ddiary.ui.screen.home

/** Callbacks Home forwards to its state holder or the shell; no business logic lives here. */
data class HomeActions(
    val onRetryLoad: () -> Unit,
    val onFullHistoryClick: () -> Unit,
    val onMinuteTick: () -> Unit,
    val onRecordClick: ((String) -> Unit)? = null,
)
