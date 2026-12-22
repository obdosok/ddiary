package com.ddiary.app.full

import android.content.Context
import android.os.BatteryManager
import com.ddiary.platform.background.Background
import com.ddiary.platform.background.BackgroundJob
import com.ddiary.platform.background.BackgroundPreferences
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.watch.WatchReadings
import com.ddiary.platform.watch.WatchServerDependencies
import com.ddiary.platform.watch.WatchServerHost
import com.ddiary.platform.watch.WatchServerState
import com.ddiary.platform.watch.WatchTreatment
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.ui.screen.settings.WatchServerSetting
import com.ddiary.ui.screen.settings.WatchServerStatus
import com.ddiary.ui.screen.settings.WatchServerSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Runs the watch server as a long-lived background job (ADR 0009 Decision 1) while the "Watch server"
 * device preference is on (spec 8.2, D218); it never asks for a tick, the service only hosts it.
 */
internal class WatchServerJob(
    val host: WatchServerHost,
    private val port: Flow<Int?>,
) : BackgroundJob {
    override val maxTickIntervalMs: Long = IDLE_TICK_MS

    override suspend fun onTick() = Unit

    override fun onStart(scope: CoroutineScope) {
        scope.launch { host.run(port) }
    }

    private companion object {
        const val IDLE_TICK_MS = 24 * 60 * 60 * 1000L
    }
}

internal fun DdiaryApplication.watchServerJob(
    preferences: BackgroundPreferences,
    logging: LoggingComponents,
    widget: WidgetDependencies,
    levelF: WatchLevelFSources,
    treatment: suspend () -> WatchTreatment,
): WatchServerJob {
    val context: Context = this
    val readings = WatchReadings.from(widget.glucoseRepository, widget.settingsRepository)
    return WatchServerJob(
        host = WatchServerHost(
            WatchServerDependencies(
                readings = readings,
                clock = logging.clock,
                idGenerator = logging.idGenerator,
                logger = logging.logger,
                batteryPercent = { batteryPercent(context) },
                extension = levelB.watchExtension(readings, logging.clock, levelF),
                treatment = treatment,
            ),
        ),
        port = preferences.watchServerPortUpdates,
    )
}

/** The Settings → Watch server row's port: the preference, the server's state and the service start. */
internal class AndroidWatchServerSystem(
    private val context: Context,
    private val preferences: BackgroundPreferences,
    private val job: WatchServerJob,
) : WatchServerSystem {
    override fun read() = WatchServerSetting(
        enabled = preferences.watchServerEnabled,
        port = preferences.watchServerPort,
        status = job.host.state.value.toStatus(),
    )

    override fun setEnabled(enabled: Boolean) {
        preferences.watchServerEnabled = enabled
        // The server lives in the background service, so turning it on makes sure the service runs.
        if (enabled && preferences.isEnabled) Background.start(context)
    }

    override fun setPort(port: Int) {
        preferences.watchServerPort = port
    }

    override fun observeStatus(): Flow<WatchServerStatus> = job.host.state.map { it.toStatus() }
}

private fun WatchServerState.toStatus(): WatchServerStatus = when (this) {
    WatchServerState.Off -> WatchServerStatus.OFF
    is WatchServerState.Listening -> WatchServerStatus.LISTENING
    is WatchServerState.Busy -> WatchServerStatus.BUSY
}

private const val FULL_BATTERY = 100

/** Battery percent for the watch face, -1 when the phone does not report it. */
private fun batteryPercent(context: Context): Int {
    val percent = context.getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return if (percent in 0..FULL_BATTERY) percent else -1
}
