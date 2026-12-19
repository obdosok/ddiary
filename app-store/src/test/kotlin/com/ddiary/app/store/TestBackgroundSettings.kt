package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.ui.screen.settings.BackgroundSettingsViewModel
import com.ddiary.ui.screen.settings.BackgroundSystem
import com.ddiary.ui.screen.settings.BackgroundSystemState

/** A Background updates state holder whose permissions are all in order, so no setup card shows. */
internal fun settledBackgroundSettingsViewModel(clock: Clock): BackgroundSettingsViewModel =
    BackgroundSettingsViewModel(
        object : BackgroundSystem {
            override fun read() = BackgroundSystemState(
                enabled = true,
                showOnLockScreen = true,
                notificationsAllowed = true,
                exactTimingAllowed = null,
                batteryOptimisationIgnored = true,
                setupCardHiddenOnDay = null,
            )

            override fun setEnabled(enabled: Boolean) = Unit

            override fun setShowOnLockScreen(show: Boolean) = Unit

            override fun openNotificationSettings() = Unit

            override fun openExactAlarmSettings() = Unit

            override fun openBatterySettings() = Unit

            override fun hideSetupCardOn(epochDay: Long) = Unit
        },
        clock,
    )
