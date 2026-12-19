package com.ddiary.ui.screen.settings

/**
 * Port to the background service and the system pages, implemented by each app's wiring because
 * `:ui-core` does not depend on `:platform:background` (ADR 0009).
 */
interface BackgroundSystem {
    fun read(): BackgroundSystemState

    /** On starts the service, off stops it and its notification; the choice persists. */
    fun setEnabled(enabled: Boolean)

    fun setShowOnLockScreen(show: Boolean)

    fun openNotificationSettings()

    fun openExactAlarmSettings()

    fun openBatterySettings()

    fun hideSetupCardOn(epochDay: Long)

    val watchServer: WatchServerSystem
}
