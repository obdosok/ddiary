package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import java.util.Locale
import kotlin.math.roundToLong

private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L

/** Localized templates of the sleep strip and its menu (UI spec 0018 section 6). */
internal data class ChartSleepLabels(
    val stageNames: Map<ChartSleepLevel, String>,
    val slept: String,
    val menuLine: String,
    val description: String,
    val legend: String,
    val range: String,
    val stageLine: String,
    val sourceLine: String,
    val sourceManual: String,
    val sourceHealthConnect: String,
    val minutes: String,
    val hoursMinutes: String,
    val hours: String,
)

private fun ChartSleepLabels.duration(locale: Locale, totalMinutes: Long): String {
    val hoursPart = (totalMinutes / MINUTES_PER_HOUR).toInt()
    val minutesPart = (totalMinutes % MINUTES_PER_HOUR).toInt()
    return when {
        hoursPart == 0 -> String.format(locale, minutes, minutesPart)
        minutesPart == 0 -> String.format(locale, hours, hoursPart)
        else -> String.format(locale, hoursMinutes, hoursPart, minutesPart)
    }
}

private fun ChartSleepLabels.sourceLabel(source: SourceId): String = when (source) {
    SourceId.MANUAL -> sourceManual
    SourceId.HEALTH_CONNECT -> sourceHealthConnect
    else -> source.value
}

internal fun ChartSleepSession.totalMinutes(): Long =
    ((endUtcMs - startUtcMs) / MILLIS_PER_MINUTE).coerceAtLeast(1L)

/** Minutes per stage name in the strip's row order; stages the source did not give are absent. */
internal fun ChartSleepSession.stageMinutes(): List<Pair<ChartSleepLevel, Long>> {
    val millis = stages.mapNotNull { span ->
        chartSleepLevel(span.stage)?.let { it to span.endUtcMs - span.startUtcMs }
    }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
    return ChartSleepLevel.entries.mapNotNull { level ->
        millis[level]?.let { level to (it.toDouble() / MILLIS_PER_MINUTE).roundToLong() }
    }.filter { it.second > 0L }
}

private fun chartSleepRange(session: ChartSleepSession, content: ChartCanvasState, labels: ChartSleepLabels): String {
    val locale = content.formatting.locale
    val start = chartMarkerTimeText(session.startUtcMs, content.offsetSecondsAt(session.startUtcMs), locale)
    val end = chartMarkerTimeText(session.endUtcMs, content.offsetSecondsAt(session.endUtcMs), locale)
    return formatTemplate(locale, labels.range, start, end)
}

private fun chartSleepSlept(session: ChartSleepSession, locale: Locale, labels: ChartSleepLabels): String =
    formatTemplate(locale, labels.slept, labels.duration(locale, session.totalMinutes()))

/** One line of the multi-marker menu: total duration and time range. */
internal fun chartSleepMenuLine(
    session: ChartSleepSession,
    content: ChartCanvasState,
    labels: ChartSleepLabels,
): String = formatTemplate(
    content.formatting.locale,
    labels.menuLine,
    chartSleepSlept(session, content.formatting.locale, labels),
    chartSleepRange(session, content, labels),
)

/** Start–end, total duration, minutes per stage when present, and the source, one per line; no score or effect text. */
internal fun chartSleepDetailLines(
    session: ChartSleepSession,
    content: ChartCanvasState,
    labels: ChartSleepLabels,
): List<String> {
    val locale = content.formatting.locale
    return buildList {
        add(chartSleepRange(session, content, labels))
        add(chartSleepSlept(session, locale, labels))
        for ((level, minutes) in session.stageMinutes()) {
            val name = labels.stageNames.getValue(level)
            add(formatTemplate(locale, labels.stageLine, name, labels.duration(locale, minutes)))
        }
        add(formatTemplate(locale, labels.sourceLine, labels.sourceLabel(session.source)))
    }
}

/** Accessibility text of a bar: total duration and time range. */
internal fun chartSleepDescription(
    session: ChartSleepSession,
    content: ChartCanvasState,
    labels: ChartSleepLabels,
): String = formatTemplate(
    content.formatting.locale,
    labels.description,
    chartSleepSlept(session, content.formatting.locale, labels),
    chartSleepRange(session, content, labels),
)

/** The four stage names, top to bottom, as accessibility text instead of drawn labels. */
internal fun chartSleepLegend(locale: Locale, labels: ChartSleepLabels): String {
    val names = labels.stageNames
    return formatTemplate(
        locale,
        labels.legend,
        names.getValue(ChartSleepLevel.AWAKE),
        names.getValue(ChartSleepLevel.REM),
        names.getValue(ChartSleepLevel.LIGHT),
        names.getValue(ChartSleepLevel.DEEP),
    )
}
