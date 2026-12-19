package com.ddiary.platform.widget

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus

/** Geometry of the widget line in bitmap pixels; [strands] break at gaps over 15 minutes. */
data class WidgetChart(
    val strands: List<List<ChartPx>>,
    val manualDots: List<ChartPx>,
    val edgeMarkers: List<ChartEdgeMarker>,
    val rangeBand: Pair<Float, Float>?,
)

private const val MINUTE_MS = 60_000L
const val WIDGET_WINDOW_MS = 4 * 60 * MINUTE_MS
const val WIDGET_GAP_LIMIT_MS = 15 * MINUTE_MS
private const val MIN_MG_DL = 40.0
private const val DEFAULT_MAX_MG_DL = 250.0
private const val MAX_MG_DL = 400.0
private const val Y_STEP_MG_DL = 50.0

/**
 * Maps the readings of the last 4 hours ending at [nowMs] to pixels: `IMPLAUSIBLE` is hidden, `LO`/`HI`
 * become edge markers, manual readings become dots, and the line breaks where two consecutive points
 * are more than 15 minutes apart (UI spec 0015 section 2, the chart rule of UI spec 0006).
 */
fun buildWidgetChart(
    readings: List<GlucoseReading>,
    nowMs: Long,
    widthPx: Float,
    heightPx: Float,
    rangeBandMgDl: Pair<Double, Double>? = null,
): WidgetChart {
    val from = nowMs - WIDGET_WINDOW_MS
    val inWindow = readings
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE && it.eventTime.utcEpochMs in from..nowMs }
        .sortedBy { it.eventTime.utcEpochMs }
    val isLine = { r: GlucoseReading ->
        (r.status == GlucosePlausibilityStatus.OK || r.status == GlucosePlausibilityStatus.OUT_OF_RANGE) &&
            r.source != SourceId.MANUAL
    }
    val maxMgDl = maxMgDlFor(inWindow.filter { it.status.isNumeric() })
    fun x(utcMs: Long) = ((utcMs - from).toDouble() / WIDGET_WINDOW_MS * widthPx).toFloat()
    fun y(mgDl: Double): Float {
        val clamped = mgDl.coerceIn(MIN_MG_DL, maxMgDl)
        return (heightPx - (clamped - MIN_MG_DL) / (maxMgDl - MIN_MG_DL) * heightPx).toFloat()
    }
    val strands = mutableListOf<List<ChartPx>>()
    val current = mutableListOf<ChartPx>()
    var lastMs = 0L
    for (reading in inWindow.filter(isLine)) {
        val ms = reading.eventTime.utcEpochMs
        if (current.isNotEmpty() && ms - lastMs > WIDGET_GAP_LIMIT_MS) {
            strands += current.toList()
            current.clear()
        }
        current += ChartPx(x(ms), y(reading.value.mgDl))
        lastMs = ms
    }
    if (current.isNotEmpty()) strands += current.toList()
    return WidgetChart(
        strands = strands,
        manualDots = inWindow
            .filter { it.source == SourceId.MANUAL && it.status.isNumeric() }
            .map { ChartPx(x(it.eventTime.utcEpochMs), y(it.value.mgDl)) },
        edgeMarkers = inWindow
            .filter { it.status == GlucosePlausibilityStatus.LO || it.status == GlucosePlausibilityStatus.HI }
            .map { ChartEdgeMarker(x(it.eventTime.utcEpochMs), it.status == GlucosePlausibilityStatus.LO) },
        rangeBand = rangeBandMgDl?.let { (low, high) -> y(high) to y(low) },
    )
}

private fun GlucosePlausibilityStatus.isNumeric() =
    this == GlucosePlausibilityStatus.OK || this == GlucosePlausibilityStatus.OUT_OF_RANGE

private fun maxMgDlFor(readings: List<GlucoseReading>): Double {
    val highest = readings.maxOfOrNull { it.value.mgDl } ?: return DEFAULT_MAX_MG_DL
    var max = DEFAULT_MAX_MG_DL
    while (highest > max && max < MAX_MG_DL) max += Y_STEP_MG_DL
    return max
}
