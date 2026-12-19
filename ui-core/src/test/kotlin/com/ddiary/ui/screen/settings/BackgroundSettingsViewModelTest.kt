package com.ddiary.ui.screen.settings

import com.ddiary.common.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class BackgroundSettingsViewModelTest {
    private val system = FakeBackgroundSystem()
    private val clock = MutableClock(DAY_ONE_NOON_MS)

    private fun viewModel() = BackgroundSettingsViewModel(system, clock)

    @Test
    fun switchStartsAndStopsTheService() {
        val viewModel = viewModel()

        viewModel.onEnabledChange(false)
        assertFalse(system.state.enabled)
        assertFalse(viewModel.state.value.enabled)

        viewModel.onEnabledChange(true)
        assertTrue(system.state.enabled)
        assertEquals(listOf(false, true), system.enabledCalls)
    }

    @Test
    fun lockScreenSwitchPersistsThroughThePort() {
        val viewModel = viewModel()

        viewModel.onLockScreenChange(false)

        assertFalse(system.state.showOnLockScreen)
        assertFalse(viewModel.state.value.showOnLockScreen)
    }

    @Test
    fun rowStatesFollowTheSystemAndAbsentRowsStayNull() {
        system.state = system.state.copy(notificationsAllowed = null, exactTimingAllowed = null)
        val state = viewModel().state.value

        assertEquals(null, state.notificationsAllowed)
        assertEquals(null, state.exactTimingAllowed)
        assertEquals(listOf(BackgroundRow.BATTERY), state.setupCardRows)
    }

    @Test
    fun resumeReReadsTheSystemState() {
        val viewModel = viewModel()
        assertEquals(
            listOf(BackgroundRow.NOTIFICATIONS, BackgroundRow.EXACT_TIMING, BackgroundRow.BATTERY),
            viewModel.state.value.setupCardRows,
        )

        system.state = system.state.copy(
            notificationsAllowed = true,
            exactTimingAllowed = true,
            batteryOptimisationIgnored = true,
        )
        viewModel.onResumed()

        assertEquals(true, viewModel.state.value.notificationsAllowed)
        assertEquals(emptyList(), viewModel.state.value.setupCardRows)
    }

    @Test
    fun notificationAllowRequestsThenOpensSettingsAfterTwoRefusals() = runTest {
        val viewModel = viewModel()

        viewModel.onAllowNotifications()
        assertEquals(BackgroundUiEffect.RequestNotificationPermission, viewModel.effects.first())
        viewModel.onNotificationPermissionResult(granted = false)
        viewModel.onAllowNotifications()
        assertEquals(BackgroundUiEffect.RequestNotificationPermission, viewModel.effects.first())
        viewModel.onNotificationPermissionResult(granted = false)
        assertEquals(0, system.notificationSettingsOpened)

        viewModel.onAllowNotifications()

        assertEquals(1, system.notificationSettingsOpened)
    }

    @Test
    fun exactTimingAndBatteryRowsOpenTheirSystemPages() {
        val viewModel = viewModel()

        viewModel.onAllowExactTiming()
        viewModel.onChangeBattery()

        assertEquals(1, system.exactAlarmSettingsOpened)
        assertEquals(1, system.batterySettingsOpened)
    }

    @Test
    fun setupCardIsHiddenForTheDayThenReturnsTomorrow() {
        val viewModel = viewModel()
        assertTrue(viewModel.state.value.setupCardRows.isNotEmpty())

        viewModel.onSetupCardHidden()
        assertEquals(emptyList(), viewModel.state.value.setupCardRows)

        clock.nowMs += HOUR_MS
        viewModel.onResumed()
        assertEquals(emptyList(), viewModel.state.value.setupCardRows)

        clock.nowMs += DAY_MS
        viewModel.onResumed()
        assertEquals(3, viewModel.state.value.setupCardRows.size)
    }

    @Test
    fun setupCardUsesTheLocalDayAndIsHiddenWhileBackgroundIsOff() {
        clock.offsetSeconds = 3 * 3_600
        val viewModel = viewModel()
        viewModel.onSetupCardHidden()
        assertEquals(DAY_ONE_NOON_MS / DAY_MS, system.state.setupCardHiddenOnDay)

        clock.nowMs = DAY_ONE_NOON_MS + 13 * HOUR_MS
        viewModel.onResumed()
        assertEquals(3, viewModel.state.value.setupCardRows.size, "local midnight passed")

        viewModel.onEnabledChange(false)
        assertEquals(emptyList(), viewModel.state.value.setupCardRows)
    }

    private class MutableClock(var nowMs: Long, var offsetSeconds: Int = 0) : Clock {
        override fun nowUtcEpochMs() = nowMs

        override fun currentUtcOffsetSeconds() = offsetSeconds
    }

    private class FakeBackgroundSystem : BackgroundSystem {
        var state = BackgroundSystemState(
            enabled = true,
            showOnLockScreen = true,
            notificationsAllowed = false,
            exactTimingAllowed = false,
            batteryOptimisationIgnored = false,
            setupCardHiddenOnDay = null,
        )
        val enabledCalls = mutableListOf<Boolean>()
        var notificationSettingsOpened = 0
        var exactAlarmSettingsOpened = 0
        var batterySettingsOpened = 0

        override fun read() = state

        override fun setEnabled(enabled: Boolean) {
            enabledCalls += enabled
            state = state.copy(enabled = enabled)
        }

        override fun setShowOnLockScreen(show: Boolean) {
            state = state.copy(showOnLockScreen = show)
        }

        override fun openNotificationSettings() {
            notificationSettingsOpened++
        }

        override fun openExactAlarmSettings() {
            exactAlarmSettingsOpened++
        }

        override fun openBatterySettings() {
            batterySettingsOpened++
        }

        override fun hideSetupCardOn(epochDay: Long) {
            state = state.copy(setupCardHiddenOnDay = epochDay)
        }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val DAY_ONE_NOON_MS = 20_000 * DAY_MS + 12 * HOUR_MS
    }
}
