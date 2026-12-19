package com.ddiary.ui.screen.settings

/** Callbacks of the Background updates section. */
data class BackgroundActions(
    val onEnabledChange: (Boolean) -> Unit = {},
    val onLockScreenChange: (Boolean) -> Unit = {},
    val onAllowNotifications: () -> Unit = {},
    val onAllowExactTiming: () -> Unit = {},
    val onChangeBattery: () -> Unit = {},
)
