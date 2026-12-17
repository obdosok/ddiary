package com.ddiary.ui.screen.settings

/** Callbacks of the Data sources section; no business logic lives here. */
data class DataSourcesActions(
    val onRefresh: () -> Unit = {},
    val onReview: () -> Unit = {},
)
