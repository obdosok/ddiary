package com.ddiary.ui.screen.settings

/** Callbacks of the row; the host launches the store, the permission screen and the settings. */
data class HealthConnectSourceActions(
    val onInstall: () -> Unit = {},
    val onAllow: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onRefresh: () -> Unit = {},
)
