package com.ddiary.app.full

import android.content.res.Resources
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.platform.widget.WidgetExtension
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.full.home.LevelBGlance
import com.ddiary.ui.full.home.LevelBGlanceLabels
import com.ddiary.ui.full.home.LevelBHomeState
import com.ddiary.ui.full.home.levelBGlance
import com.ddiary.ui.full.home.levelBGlanceLabels
import com.ddiary.ui.full.home.levelBNotificationParts
import com.ddiary.ui.reading.NotificationLabels
import com.ddiary.ui.reading.NotificationText
import com.ddiary.ui.reading.ReadingSummaryDisplay
import com.ddiary.ui.reading.notificationText
import com.ddiary.ui.reading.summarizeLatestReading
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/** Level B state for the background surfaces: target range, fresh range status and app trend (UI spec 0015). */
internal fun LevelBWiring.observeGlance(
    unit: Flow<DisplayUnit>,
    resources: Resources,
): Flow<LevelBGlance> = combine(observeTargetRange(), observeLatestRangeStatus(), observeGlucoseTrend(), unit) {
        range, status, trend, displayUnit ->
    levelBGlance(
        LevelBHomeState(range, status, trend, null), displayUnit,
        glucoseFormatter(resources, Locale.getDefault()),
        levelBGlanceLabels(resources),
    )
}

/** One reading of the Level B state for a widget update; the store app has no such provider. */
internal suspend fun LevelBWiring.currentWidgetExtension(
    unit: DisplayUnit,
    formatter: GlucoseFormatter,
    labels: LevelBGlanceLabels,
): WidgetExtension = levelBGlance(
    state = LevelBHomeState(
        range = observeTargetRange().first(),
        status = observeLatestRangeStatus().first(),
        trend = observeGlucoseTrend().first(),
        timeInRange = null,
    ),
    unit = unit,
    formatter = formatter,
    labels = labels,
).toWidgetExtension()

internal fun LevelBGlance.toWidgetExtension() = WidgetExtension(
    rangeBandMgDl = rangeBandMgDl,
    valueColorArgb = valueColorArgb,
    valueColorNightArgb = valueColorNightArgb,
    appArrowText = appArrowText,
    deltaText = deltaText,
    spokenSuffix = spokenSuffix,
)

/** The Level A notification text with the Level B items for a fresh reading; stale and empty stay Level A. */
internal fun levelBNotificationText(
    reading: GlucoseReading?,
    nowMs: Long,
    display: ReadingSummaryDisplay,
    labels: NotificationLabels,
    glance: LevelBGlance?,
): NotificationText {
    val summary = reading?.let { summarizeLatestReading(it, nowMs, display) }
        ?: return notificationText(null, null, labels)
    val parts = levelBNotificationParts(summary, glance)
    val base = notificationText(parts.summary, reading, labels)
    return parts.rangeText?.let { base.copy(text = it) } ?: base
}

internal class NotificationEnvironment(
    val nowMs: () -> Long,
    val displayFor: (DisplayUnit) -> ReadingSummaryDisplay,
    val labels: () -> NotificationLabels,
)

/** [levelBNotificationText] on every change of the reading, unit or Level B state, and once a minute for the age. */
internal fun observeLevelBNotificationText(
    latest: Flow<GlucoseReading?>,
    unit: Flow<DisplayUnit>,
    glance: Flow<LevelBGlance?>,
    environment: NotificationEnvironment,
): Flow<NotificationText> {
    val minutes = flow {
        while (true) {
            emit(Unit)
            delay(MINUTE_MS)
        }
    }
    return combine(latest, unit, glance, minutes) { reading, displayUnit, levelB, _ ->
        levelBNotificationText(
            reading,
            environment.nowMs(),
            environment.displayFor(displayUnit),
            environment.labels(),
            levelB,
        )
    }.distinctUntilChanged()
}

private const val MINUTE_MS = 60_000L
