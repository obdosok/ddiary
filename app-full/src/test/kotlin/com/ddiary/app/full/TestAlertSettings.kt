package com.ddiary.app.full

import androidx.compose.runtime.mutableStateOf
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.insights.AlertSettings
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.LevelBSettingsStore
import com.ddiary.insights.ObserveTargetRangeUseCase
import com.ddiary.insights.TargetRange
import com.ddiary.ui.full.settings.AlertSystemStatus
import com.ddiary.ui.full.settings.GlucoseAlertSettingsViewModel
import com.ddiary.ui.screen.settings.BackgroundSystem
import com.ddiary.ui.screen.settings.BackgroundSystemState
import com.ddiary.ui.screen.settings.WatchServerSetting
import com.ddiary.ui.screen.settings.WatchServerStatus
import com.ddiary.ui.screen.settings.WatchServerSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

internal class InMemoryLevelBSettingsStore : LevelBSettingsStore {
    val savedAlerts = mutableListOf<AlertSettings>()
    private val range = MutableStateFlow<TargetRange?>(null)
    private val alerts = MutableStateFlow(AlertSettings())

    override fun observeTargetRange(): Flow<TargetRange?> = range

    override suspend fun saveTargetRange(range: TargetRange) {
        this.range.value = range
    }

    override fun observeAlertSettings(): Flow<AlertSettings> = alerts

    override suspend fun saveAlertSettings(settings: AlertSettings) {
        savedAlerts += settings
        alerts.value = settings
    }

    private val period = MutableStateFlow<AnalyticsPeriod?>(null)

    override fun observeAnalyticsPeriod(): Flow<AnalyticsPeriod?> = period

    override suspend fun saveAnalyticsPeriod(period: AnalyticsPeriod) {
        this.period.value = period
    }

    private val dextroseGrams = MutableStateFlow<Double?>(null)

    override fun observeDextroseTabletGrams(): Flow<Double?> = dextroseGrams

    override suspend fun saveDextroseTabletGrams(grams: Double) {
        dextroseGrams.value = grams
    }
}

internal class FakeAlertSettingsSystem(var status: AlertSystemStatus = AlertSystemStatus()) : AlertSettingsSystem {
    var notificationSettingsOpened = 0
    var dndSettingsOpened = 0
    var backgroundTurnedOn = 0

    override fun read() = status

    override fun openNotificationSettings() {
        notificationSettingsOpened += 1
    }

    override fun openDndAccessSettings() {
        dndSettingsOpened += 1
    }

    override fun turnOnBackgroundUpdates() {
        backgroundTurnedOn += 1
        status = status.copy(backgroundUpdatesOff = false)
    }
}

/** A background port with the service on or off and a record of what was asked of it. */
internal class FakeBackgroundSystem(var serviceOn: Boolean = true) : BackgroundSystem {
    var notificationSettingsOpened = 0

    override fun read() = BackgroundSystemState(
        enabled = serviceOn,
        showOnLockScreen = true,
        notificationsAllowed = true,
        exactTimingAllowed = null,
        batteryOptimisationIgnored = true,
        setupCardHiddenOnDay = null,
    )

    override fun setEnabled(enabled: Boolean) {
        serviceOn = enabled
    }

    override fun setShowOnLockScreen(show: Boolean) = Unit

    override fun openNotificationSettings() {
        notificationSettingsOpened += 1
    }

    override fun openExactAlarmSettings() = Unit

    override fun openBatterySettings() = Unit

    override fun hideSetupCardOn(epochDay: Long) = Unit

    override val watchServer = object : WatchServerSystem {
        override fun read() = WatchServerSetting()

        override fun setEnabled(enabled: Boolean) = Unit

        override fun setPort(port: Int) = Unit

        override fun observeStatus() = emptyFlow<WatchServerStatus>()
    }
}

/** An alert settings holder over an in-memory store, for shell tests that never open the screen. */
internal fun alertSettingsHost(
    idGenerator: IdGenerator,
    clock: Clock,
    logger: Logger,
    store: LevelBSettingsStore = InMemoryLevelBSettingsStore(),
    system: AlertSettingsSystem = FakeAlertSettingsSystem(),
) = AlertSettingsHost(
    viewModel = GlucoseAlertSettingsViewModel(store, ObserveTargetRangeUseCase(store), idGenerator, clock, logger),
    system = system,
    open = mutableStateOf(false),
)
