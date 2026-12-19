package com.ddiary.app.store

import android.app.Application
import com.ddiary.common.TraceId
import com.ddiary.platform.background.Background
import com.ddiary.platform.background.BackgroundPreferences
import com.ddiary.platform.background.BackgroundSetup
import com.ddiary.platform.background.CadencedJob
import com.ddiary.platform.background.OngoingNotification
import com.ddiary.platform.background.OngoingNotificationContent
import com.ddiary.platform.logging.LoggingComponents
import com.ddiary.platform.widget.WidgetDependencies
import com.ddiary.platform.widget.refreshWidget
import com.ddiary.ui.R
import com.ddiary.ui.reading.notificationLabels
import com.ddiary.ui.reading.observeNotificationText
import com.ddiary.ui.reading.readingSummaryDisplay
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * Registers the background service's work (ADR 0009): the companion sync at the CGM cadence, the
 * widget refresh after it, and the ongoing notification; starts the service when the app opens
 * with "Background updates" on. Needs the sync slice, so `widgetWiring` calls it after `syncSlice`.
 */
internal fun DdiaryApplication.installBackground(logging: LoggingComponents, widget: WidgetDependencies) {
    val preferences = BackgroundPreferences.create(this)
    val job = CadencedJob(
        clock = logging.clock,
        poll = { sync.syncLocalCompanion(TraceId(logging.idGenerator.nextId())) },
        newestReadingMs = { widget.glucoseRepository.observeLatestReading().first()?.eventTime?.utcEpochMs },
        afterPoll = { refreshWidget(this, widget) },
    )
    Background.install(
        BackgroundSetup(
            jobs = listOf(job),
            content = notificationContent(preferences, logging, widget),
            channelName = getString(R.string.background_channel_name),
            logger = logging.logger,
            clock = logging.clock,
            ids = logging.idGenerator,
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
    val texts = observeNotificationText(
        latest = widget.glucoseRepository.observeLatestReading(),
        unit = widget.settingsRepository.observeDisplayUnit(),
        nowMs = logging.clock::nowUtcEpochMs,
        displayFor = { readingSummaryDisplay(resources, Locale.getDefault(), it) },
        labels = { notificationLabels(resources) },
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
