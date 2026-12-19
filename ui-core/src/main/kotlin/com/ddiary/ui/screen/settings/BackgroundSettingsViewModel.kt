package com.ddiary.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ddiary.common.Clock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * State holder of Settings → Background updates and the Home setup card (UI spec 0015 sections 2
 * and 4): reads the system through [BackgroundSystem] again whenever the screen resumes, because
 * permissions change outside the app.
 */
class BackgroundSettingsViewModel(
    private val system: BackgroundSystem,
    private val clock: Clock,
) : ViewModel() {
    private val mutableState = MutableStateFlow(readState())
    private val effectChannel = Channel<BackgroundUiEffect>(Channel.BUFFERED)
    private var notificationRefusals = 0

    val state: StateFlow<BackgroundUiState> = mutableState.asStateFlow()
    val effects: Flow<BackgroundUiEffect> = effectChannel.receiveAsFlow()

    /** The Watch server row of UI spec 0015 section 2, which follows the server and not the screen's resume. */
    val watch = WatchServerSettingsController(system.watchServer)

    fun onResumed() = refresh()

    fun onEnabledChange(enabled: Boolean) {
        system.setEnabled(enabled)
        refresh()
    }

    fun onLockScreenChange(show: Boolean) {
        system.setShowOnLockScreen(show)
        refresh()
    }

    /** Asks for the permission; after two refusals Android no longer shows a dialog, so the app's page opens. */
    fun onAllowNotifications() {
        if (notificationRefusals >= MAX_REFUSALS) {
            system.openNotificationSettings()
        } else {
            effectChannel.trySend(BackgroundUiEffect.RequestNotificationPermission)
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (!granted) notificationRefusals++
        refresh()
    }

    fun onAllowExactTiming() = system.openExactAlarmSettings()

    fun onChangeBattery() = system.openBatterySettings()

    /** "Not now" and "Set up" both hide the card for the rest of today. */
    fun onSetupCardHidden() {
        system.hideSetupCardOn(clock.localEpochDay())
        refresh()
    }

    private fun refresh() {
        mutableState.value = readState()
    }

    private fun readState(): BackgroundUiState {
        val read = system.read()
        val rows = buildList {
            if (read.notificationsAllowed == false) add(BackgroundRow.NOTIFICATIONS)
            if (read.exactTimingAllowed == false) add(BackgroundRow.EXACT_TIMING)
            if (!read.batteryOptimisationIgnored) add(BackgroundRow.BATTERY)
        }
        val due = read.enabled && read.setupCardHiddenOnDay != clock.localEpochDay()
        return BackgroundUiState(
            enabled = read.enabled,
            showOnLockScreen = read.showOnLockScreen,
            notificationsAllowed = read.notificationsAllowed,
            exactTimingAllowed = read.exactTimingAllowed,
            batteryOptimisationIgnored = read.batteryOptimisationIgnored,
            setupCardRows = if (due) rows else emptyList(),
        )
    }

    private companion object {
        const val MAX_REFUSALS = 2
    }
}

private const val MS_PER_SECOND = 1_000L
private const val MS_PER_DAY = 86_400_000L

private fun Clock.localEpochDay(): Long =
    Math.floorDiv(nowUtcEpochMs() + currentUtcOffsetSeconds() * MS_PER_SECOND, MS_PER_DAY)

/** Builds the Background updates state holder from the app's port. */
fun backgroundSettingsViewModelFactory(system: BackgroundSystem, clock: Clock): ViewModelProvider.Factory =
    viewModelFactory { initializer { BackgroundSettingsViewModel(system, clock) } }
