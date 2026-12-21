package com.ddiary.ui.full.settings

/** Callbacks the screen forwards to its state holder and to the system screens. */
data class GlucoseAlertSettingsActions(
    val onBack: () -> Unit = {},
    val onLowEnabledChanged: (Boolean) -> Unit = {},
    val onHighEnabledChanged: (Boolean) -> Unit = {},
    val onRescuePauseEnabledChanged: (Boolean) -> Unit = {},
    val onPickerOpen: (AlertPicker) -> Unit = {},
    val onPickerChosen: (Int?) -> Unit = {},
    val onPickerCancel: () -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    val onTurnOnBackgroundUpdates: () -> Unit = {},
    val onOpenDndSettings: () -> Unit = {},
)
