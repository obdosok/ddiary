package com.ddiary.ui.screen.history

import com.ddiary.diary.HistoryRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.format.formatTemplate
import java.util.Locale

private const val MS_PER_MINUTE = 60_000L

/**
 * Maps an activity session onto its History row: type, time range, duration and intensity
 * (docs/specs/ui/0018-activity-band-and-manual-activity.md); the details lines serve the read-only
 * view of an imported session.
 */
internal fun mapActivityRow(record: HistoryRecord.Activity, display: HistoryDisplay): HistoryRowUi {
    val session = record.session
    val labels = display.activity
    val formatter = display.insulinFormatter
    val minutes = ((session.endUtcMs - session.start.utcEpochMs) / MS_PER_MINUTE).coerceAtLeast(1L).toInt()
    val duration = String.format(Locale.ROOT, labels.durationTemplate, minutes)
    val isManual = session.source == SourceId.MANUAL
    val sourceName = if (isManual) labels.sourceManual else session.source.displayName(labels)
    val startText = formatter.formatTime(session.start)
    val endText = formatter.formatTime(EventTime(session.endUtcMs, session.start.utcOffsetSeconds))
    val intensity = session.intensity?.let { labels.intensities.getValue(it) }
    val typeLabel = labels.types.getValue(session.type)
    val details = buildList {
        add(typeLabel)
        add(formatTemplate(labels.detailRangeTemplate, startText, endText))
        add(duration)
        intensity?.let { add(formatTemplate(labels.detailIntensityTemplate, it)) }
        add(formatTemplate(labels.detailSourceTemplate, sourceName))
    }
    return HistoryRowUi(
        id = session.id,
        kind = TimelineRecordKind.ACTIVITY,
        title = typeLabel,
        subtitle = listOfNotNull(duration, intensity, sourceName.takeUnless { isManual })
            .joinToString(display.subtitleSeparator),
        eventTimeText = formatTemplate(labels.rowRangeTemplate, startText, endText),
        activity = HistoryActivityUi(isManual = isManual, detailLines = details, start = session.start),
    )
}

private fun SourceId.displayName(labels: HistoryActivityDisplay): String =
    if (this == SourceId.HEALTH_CONNECT) labels.sourceHealthConnect else value
