package com.ddiary.app.full

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.ddiary.cgmdirect.AndroidBluetooth
import com.ddiary.common.TraceId
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.MealRepository
import com.ddiary.platform.background.Background
import com.ddiary.platform.background.BackgroundPreferences
import com.ddiary.platform.background.BackgroundSetup
import com.ddiary.platform.background.CadencedJob
import com.ddiary.platform.background.OngoingNotification
import com.ddiary.platform.background.OngoingNotificationContent
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.watch.watchTreatments
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.refreshWidget
import com.ddiary.ui.R
import com.ddiary.ui.full.R as FullR
import com.ddiary.ui.reading.notificationLabels
import com.ddiary.ui.reading.readingSummaryDisplay
import com.ddiary.ui.screen.settings.BackgroundSystem
import com.ddiary.ui.screen.settings.BackgroundSystemState
import com.ddiary.ui.screen.settings.WatchServerSystem
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Registers the background service's work (ADR 0009): the companion sync at the CGM cadence, the
 * widget refresh after it, and the ongoing notification; starts the service when the app opens
 * with "Background updates" on. Needs the sync slice, so `widgetWiring` calls it after `syncSlice`.
 */
internal fun DdiaryApplication.installBackground(
    logging: LoggingComponents,
    widget: WidgetDependencies,
    mealRepository: MealRepository,
    insulinRepository: InsulinRangeReadRepository,
) {
    val preferences = BackgroundPreferences.create(this)
    val levelF = WatchLevelFSources(
        forecast = forecast.forecast,
        snapshotAt = forecast.sources.snapshotAt,
        hypoAlert = hypoAlertState,
        hintText = { resources.getString(FullR.string.watch_forecast_hint, it.value, it.low, it.high) },
    )
    val treatment = watchTreatments(insulinRepository, mealRepository, logging.clock)
    val watch = watchServerJob(preferences, logging, widget, levelF, treatment)
    backgroundSystem = AndroidBackgroundSystem(this, preferences, AndroidWatchServerSystem(this, preferences, watch))
    val job = CadencedJob(
        clock = logging.clock,
        poll = { sync.syncLocalCompanion(TraceId(logging.idGenerator.nextId())) },
        newestReadingMs = { widget.glucoseRepository.observeLatestReading().first()?.eventTime?.utcEpochMs },
        afterPoll = { refreshWidget(this, widget) },
    )
    Background.install(
        BackgroundSetup(
            jobs = listOf(
                job,
                watch,
                cgmDirect.job,
                glucoseAlertJob(logging, widget, mealRepository),
                forecast,
            ),
            content = notificationContent(preferences, logging, widget),
            channelName = getString(R.string.background_channel_name),
            logger = logging.logger,
            clock = logging.clock,
            ids = logging.idGenerator,
            isTypeAllowed = { foregroundTypeAllowed(it, AndroidBluetooth.canConnect(this)) },
            isEnabled = { preferences.isEnabled },
        ),
    )
    registerActivityLifecycleCallbacks(
        ForegroundSyncLifecycleCallbacks(ForegroundSyncTrigger { if (preferences.isEnabled) Background.start(this) }),
    )
}

private fun DdiaryApplication.notificationContent(
    preferences: BackgroundPreferences,
    logging: LoggingComponents,
    widget: WidgetDependencies,
): OngoingNotificationContent {
    val publicTitle = { getString(R.string.background_notification_public) }
    val unit = widget.settingsRepository.observeDisplayUnit()
    val texts = observeLevelBNotificationText(
        latest = widget.glucoseRepository.observeLatestReading(),
        unit = unit,
        glance = levelB.observeGlance(unit, resources),
        environment = NotificationEnvironment(
            nowMs = logging.clock::nowUtcEpochMs,
            displayFor = { readingSummaryDisplay(resources, Locale.getDefault(), it) },
            labels = { notificationLabels(resources) },
        ),
    )
    return object : OngoingNotificationContent {
        override val initial = OngoingNotification(
            title = getString(R.string.background_waiting),
            text = "",
            showOnLockScreen = preferences.showOnLockScreen,
            publicTitle = publicTitle(),
        )
        override val updates: Flow<OngoingNotification> =
            combine(texts, preferences.showOnLockScreenUpdates) { text, show ->
                OngoingNotification(text.title, text.text, show, publicTitle())
            }
    }
}

/**
 * The Settings → Background updates port (UI spec 0015): the same preferences instance the
 * notification observes, the service start and stop, and the system pages; exact timing is a
 * permission row only in `store` (`full` holds `USE_EXACT_ALARM`).
 */
private class AndroidBackgroundSystem(
    private val context: Context,
    private val preferences: BackgroundPreferences,
    override val watchServer: WatchServerSystem,
) : BackgroundSystem {
    override fun read() = BackgroundSystemState(
        enabled = preferences.isEnabled,
        showOnLockScreen = preferences.showOnLockScreen,
        notificationsAllowed = notificationsAllowed(),
        // `full` holds USE_EXACT_ALARM, so exact timing is never a row here (UI spec 0015).
        exactTimingAllowed = null,
        batteryOptimisationIgnored = context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName),
        setupCardHiddenOnDay = preferences.setupCardHiddenOnDay,
    )

    override fun setEnabled(enabled: Boolean) {
        preferences.isEnabled = enabled
        if (enabled) Background.start(context) else Background.stop(context)
    }

    override fun setShowOnLockScreen(show: Boolean) {
        preferences.showOnLockScreen = show
    }

    override fun openNotificationSettings() = openSettings(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )

    override fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        openSettings(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.fromParts("package", context.packageName, null)),
        )
    }

    override fun openBatterySettings() = openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))

    override fun hideSetupCardOn(epochDay: Long) {
        preferences.setupCardHiddenOnDay = epochDay
    }

    private fun notificationsAllowed(): Boolean? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            null
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        }


    /** Falls back to the app's own details page on a phone without the specific settings page. */
    private fun openSettings(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
