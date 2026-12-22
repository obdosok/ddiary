package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val HEART_RATE_TOLERANCE_MS = 60_000L

/** What the band knows at a tapped time; at least one of the values is set. */
internal data class ChartActivityPoint(val utcMs: Long, val heartRate: Int?, val steps: Int?)

/** Nearest heart rate within a minute and the mean of the 5-minute steps bin; `null` when neither exists. */
internal fun chartActivityPointAt(data: ChartActivityData, utcMs: Long): ChartActivityPoint? {
    val heartRate = data.samples
        .filter { it.metric == ActivityMetric.HEART_RATE && abs(it.utcMs - utcMs) <= HEART_RATE_TOLERANCE_MS }
        .minByOrNull { abs(it.utcMs - utcMs) }
        ?.value?.roundToInt()
    val steps = chartActivityStepMeans(data.samples)[chartActivityStepBinStart(utcMs)]
    return if (heartRate == null && steps == null) null else ChartActivityPoint(utcMs, heartRate, steps)
}

/**
 * The message of a tap on the band: only when the tap hit no marker, session or sleep bar
 * ([hits] empty), inside the band's rows under the plot (UI spec 0018 "Tap outside a session").
 */
internal fun chartActivityPointTap(
    data: ChartActivityData,
    hits: List<ChartMarkerTarget>,
    geometry: ChartGeometry?,
    point: ChartTapPoint,
): ChartActivityPoint? {
    val plot = geometry?.takeIf { hits.isEmpty() && !data.isEmpty && point.isInBandOf(it) } ?: return null
    val viewport = plot.viewport
    return chartActivityPointAt(data, viewport.startUtcMs + (point.x / plot.size.width * viewport.spanMillis).toLong())
}

private fun ChartTapPoint.isInBandOf(geometry: ChartGeometry): Boolean {
    val top = geometry.size.height
    return y in top..(top + activityBandHeightPx) && x in 0f..geometry.size.width
}

internal fun chartActivityPointText(
    point: ChartActivityPoint,
    content: ChartCanvasState,
    labels: ChartActivityLabels,
): String {
    val locale: Locale = content.formatting.locale
    val time = chartMarkerTimeText(point.utcMs, content.offsetSecondsAt(point.utcMs), locale)
    val heartRate = point.heartRate
    val steps = point.steps
    return when {
        heartRate != null && steps != null -> String.format(locale, labels.pointBoth, time, heartRate, steps)
        heartRate != null -> String.format(locale, labels.pointHeartRate, time, heartRate)
        else -> String.format(locale, labels.pointSteps, time, checkNotNull(steps))
    }
}
