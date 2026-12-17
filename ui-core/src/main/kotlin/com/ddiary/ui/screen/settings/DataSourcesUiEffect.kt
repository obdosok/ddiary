package com.ddiary.ui.screen.settings

/** One-shot result of a user-initiated sync, shown as a snackbar (UI spec 0006 section 3). */
sealed interface DataSourcesUiEffect {
    data class Synced(val written: Int) : DataSourcesUiEffect

    data object UpToDate : DataSourcesUiEffect

    data object Unreachable : DataSourcesUiEffect

    data object Failed : DataSourcesUiEffect
}
