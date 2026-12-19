package com.ddiary.ui.screen.settings

/**
 * System state of the background service as the apps read it. A null permission means the row does
 * not apply here (notifications before Android 13; exact timing in `full`).
 */
data class BackgroundSystemState(
    val enabled: Boolean,
    val showOnLockScreen: Boolean,
    val notificationsAllowed: Boolean?,
    val exactTimingAllowed: Boolean?,
    val batteryOptimisationIgnored: Boolean,
    val setupCardHiddenOnDay: Long?,
)
