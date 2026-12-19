package com.ddiary.ui.screen.settings

/** Callbacks of the Background updates section. */
data class BackgroundActions(
    val onEnabledChange: (Boolean) -> Unit = {},
    val onLockScreenChange: (Boolean) -> Unit = {},
    val onAllowNotifications: () -> Unit = {},
    val onAllowExactTiming: () -> Unit = {},
    val onChangeBattery: () -> Unit = {},
    val onWatchEnabledChange: (Boolean) -> Unit = {},
    val onWatchPortChange: (Int) -> Unit = {},
)

/** The section's callbacks wired to its state holder. */
fun backgroundActions(viewModel: BackgroundSettingsViewModel) = BackgroundActions(
    onEnabledChange = viewModel::onEnabledChange,
    onLockScreenChange = viewModel::onLockScreenChange,
    onAllowNotifications = viewModel::onAllowNotifications,
    onAllowExactTiming = viewModel::onAllowExactTiming,
    onChangeBattery = viewModel::onChangeBattery,
    onWatchEnabledChange = viewModel.watch::onEnabledChange,
    onWatchPortChange = viewModel.watch::onPortChange,
)
