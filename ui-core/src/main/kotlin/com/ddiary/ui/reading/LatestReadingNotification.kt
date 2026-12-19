package com.ddiary.ui.reading

import android.content.res.Resources
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.R
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderSource
import com.ddiary.ui.screen.home.NO_VALUE
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.util.Locale

/** Title and text of the ongoing notification (UI spec 0015 sections 2 and 3). */
data class NotificationText(val title: String, val text: String)

/** Localized copy of the notification that the reading summary does not already carry. */
data class NotificationLabels(
    val waiting: String,
    val staleAgeTemplate: String,
    val noDataTemplate: String,
    val trendFromSource: String,
    val companion: String,
    val fingerstick: String,
)

fun notificationLabels(resources: Resources) = NotificationLabels(
    waiting = resources.getString(R.string.background_waiting),
    staleAgeTemplate = resources.getString(R.string.header_stale_age),
    noDataTemplate = resources.getString(R.string.header_no_data_card),
    trendFromSource = resources.getString(R.string.header_trend_from_source),
    companion = resources.getString(R.string.history_source_companion),
    fingerstick = resources.getString(R.string.history_row_fingerstick),
)

/** "142 mg/dL ↗ · 12:05" with the source and trend line below; [summary] is null before any reading. */
fun notificationText(
    summary: LatestReadingSummary?,
    reading: GlucoseReading?,
    labels: NotificationLabels,
): NotificationText {
    if (summary == null || reading == null) return NotificationText(labels.waiting, "")
    val time = "%02d:%02d".format(Locale.ROOT, reading.eventTime.hour, reading.eventTime.minute)
    val source = sourceLine(summary, labels)
    return when (summary.freshness) {
        HomeHeaderFreshness.FRESH -> NotificationText(valueTitle(summary, time), source)
        HomeHeaderFreshness.STALE -> NotificationText(
            valueTitle(summary, time),
            listOf(labels.staleAgeTemplate.format(summary.ageText), source).filter { it.isNotEmpty() }
                .joinToString(SEPARATOR),
        )
        HomeHeaderFreshness.NO_DATA -> NotificationText(
            "$NO_VALUE$SEPARATOR$time",
            labels.noDataTemplate.format(summary.ageText),
        )
    }
}

private fun valueTitle(summary: LatestReadingSummary, time: String): String {
    val arrow = summary.arrowText?.let { " $it" }.orEmpty()
    return "${summary.valueText} ${summary.unitText}$arrow$SEPARATOR$time"
}

private fun sourceLine(summary: LatestReadingSummary, labels: NotificationLabels): String {
    val label = when (summary.source) {
        HomeHeaderSource.COMPANION -> labels.companion
        HomeHeaderSource.FINGERSTICK -> labels.fingerstick
        HomeHeaderSource.OTHER -> null
    }
    return listOfNotNull(label, labels.trendFromSource.takeIf { summary.arrowText != null }).joinToString(SEPARATOR)
}

/**
 * The notification text for every change of the latest reading or the unit, and once a minute so
 * the age stays current. Nothing here is logged.
 */
fun observeNotificationText(
    latest: Flow<GlucoseReading?>,
    unit: Flow<DisplayUnit>,
    nowMs: () -> Long,
    displayFor: (DisplayUnit) -> ReadingSummaryDisplay,
    labels: () -> NotificationLabels,
): Flow<NotificationText> {
    val minutes = flow {
        while (true) {
            emit(Unit)
            delay(MINUTE_MS)
        }
    }
    return combine(latest, unit, minutes) { reading, displayUnit, _ ->
        val summary = reading?.let { summarizeLatestReading(it, nowMs(), displayFor(displayUnit)) }
        notificationText(summary, reading, labels())
    }.distinctUntilChanged()
}

private const val SEPARATOR = " · "
private const val MINUTE_MS = 60_000L
