package com.ddiary.ui.screen.settings

/** Immutable state of the Background updates section and the Home setup card. */
data class BackgroundUiState(
    val enabled: Boolean = true,
    val showOnLockScreen: Boolean = true,
    val notificationsAllowed: Boolean? = null,
    val exactTimingAllowed: Boolean? = null,
    val batteryOptimisationIgnored: Boolean = false,
    val watch: WatchServerSetting = WatchServerSetting(),
    /** Rows still missing while the Home setup card is due; empty hides the card. */
    val setupCardRows: List<BackgroundRow> = emptyList(),
)
