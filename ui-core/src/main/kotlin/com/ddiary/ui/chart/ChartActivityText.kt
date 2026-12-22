package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import java.util.Locale

private const val MILLIS_PER_MINUTE = 60_000L

/** Localized templates of the activity band, its spans and their menu (UI spec 0018 section 6). */
internal data class ChartActivityLabels(
    val types: Map<ActivityType, String>,
    val intensities: Map<ActivityIntensity, String>,
    val sourceManual: String,
    val sourceHealthConnect: String,
    val menuLine: String,
    val range: String,
    val duration: String,
    val intensityLine: String,
    val sourceLine: String,
    val sessionDescription: String,
    val scaleBpm: String,
    val scaleSteps: String,
    val heartRateDescription: String,
    val stepsDescription: String,
    val stepsStripDescription: String,
    val pointHeartRate: String,
    val pointSteps: String,
    val pointBoth: String,
    val emptyDescription: String,
)

internal fun ChartActivityLabels.scaleLabel(scale: ChartActivityScale): String =
    if (scale == ChartActivityScale.HEART_RATE) scaleBpm else scaleSteps

private fun ChartActivityLabels.typeLabel(session: ChartActivitySession): String =
    types.getValue(session.type)

private fun ChartActivityLabels.sourceLabel(source: SourceId): String = when (source) {
    SourceId.MANUAL -> sourceManual
    SourceId.HEALTH_CONNECT -> sourceHealthConnect
    else -> source.value
}

private fun chartActivityRange(
    session: ChartActivitySession,
    content: ChartCanvasState,
    labels: ChartActivityLabels,
): String {
    val locale = content.formatting.locale
    val start = chartMarkerTimeText(session.startUtcMs, content.offsetSecondsAt(session.startUtcMs), locale)
    val end = chartMarkerTimeText(session.endUtcMs, content.offsetSecondsAt(session.endUtcMs), locale)
    return formatTemplate(locale, labels.range, start, end)
}

/** One line of the multi-marker menu: type and time range. */
internal fun chartActivityMenuLine(
    session: ChartActivitySession,
    content: ChartCanvasState,
    labels: ChartActivityLabels,
): String = formatTemplate(
    content.formatting.locale,
    labels.menuLine,
    labels.typeLabel(session),
    chartActivityRange(session, content, labels),
)

/** Type, time range, duration, intensity if set, and source of a tapped span, one per line. */
internal fun chartActivityDetailLines(
    session: ChartActivitySession,
    content: ChartCanvasState,
    labels: ChartActivityLabels,
): List<String> {
    val locale: Locale = content.formatting.locale
    val minutes = ((session.endUtcMs - session.startUtcMs) / MILLIS_PER_MINUTE).coerceAtLeast(1L).toInt()
    return buildList {
        add(labels.typeLabel(session))
        add(chartActivityRange(session, content, labels))
        add(String.format(locale, labels.duration, minutes))
        session.intensity?.let { add(formatTemplate(locale, labels.intensityLine, labels.intensities.getValue(it))) }
        add(formatTemplate(locale, labels.sourceLine, labels.sourceLabel(session.source)))
    }
}

/** Accessibility text of a span: its type and time range, never the type glyph alone. */
internal fun chartActivityDescription(
    session: ChartActivitySession,
    content: ChartCanvasState,
    labels: ChartActivityLabels,
): String {
    val locale = content.formatting.locale
    val start = chartMarkerTimeText(session.startUtcMs, content.offsetSecondsAt(session.startUtcMs), locale)
    val end = chartMarkerTimeText(session.endUtcMs, content.offsetSecondsAt(session.endUtcMs), locale)
    return formatTemplate(locale, labels.sessionDescription, labels.typeLabel(session), start, end)
}

/** Accessibility text of the band: lowest and highest value, steps when the strip shows, no zone words. */
internal fun chartActivityBandDescription(
    band: ChartActivityBandState,
    locale: Locale,
    labels: ChartActivityLabels,
): String {
    val lowest = band.lowestValue
    val highest = band.highestValue
    if (lowest == null || highest == null) return labels.emptyDescription
    val template = when (band.scale) {
        ChartActivityScale.HEART_RATE -> labels.heartRateDescription
        ChartActivityScale.STEPS -> labels.stepsDescription
    }
    val steps = band.highestStepsMean?.let { ". " + String.format(locale, labels.stepsStripDescription, it) }.orEmpty()
    return String.format(locale, template, lowest, highest) + steps
}
