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
    val forecast: ForecastGeometry? = null,
)

/** The forecast in pixels: the line, the closed band polygon (upper edge forward, lower edge back) and "now". */
data class ForecastGeometry(val line: List<ChartPx>, val band: List<ChartPx>, val nowX: Float)

/** What the chart draws besides the readings: the Level B target band and the Level F forecast points. */
data class ChartOverlays(
    val rangeBandMgDl: Pair<Double, Double>? = null,
    val forecast: List<WidgetForecastPoint>? = null,
)

private const val MINUTE_MS = 60_000L
const val WIDGET_WINDOW_MS = 4 * 60 * MINUTE_MS
const val WIDGET_GAP_LIMIT_MS = 15 * MINUTE_MS
const val WIDGET_FORECAST_MS = 60 * MINUTE_MS
private const val MIN_MG_DL = 40.0
private const val DEFAULT_MAX_MG_DL = 250.0
private const val MAX_MG_DL = 400.0
private const val Y_STEP_MG_DL = 50.0

/** The right edge of the chart: [nowMs], or one hour later while a forecast is drawn. */
fun widgetWindowEndMs(nowMs: Long, forecastShown: Boolean): Long =
    nowMs + if (forecastShown) WIDGET_FORECAST_MS else 0L

fun buildWidgetChart(
    readings: List<GlucoseReading>,
    nowMs: Long,
    widthPx: Float,
    heightPx: Float,
    rangeBandMgDl: Pair<Double, Double>? = null,
): WidgetChart = buildWidgetChart(readings, nowMs, widthPx, heightPx, ChartOverlays(rangeBandMgDl))

/**
 * Maps the readings of the last 4 hours ending at [nowMs] to pixels: `IMPLAUSIBLE` is hidden, `LO`/`HI`
 * become edge markers, manual readings become dots, and the line breaks where two consecutive points
 * are more than 15 minutes apart (UI spec 0015 section 2, the chart rule of UI spec 0006). With forecast
 * points in [overlays] the window gains one hour on the right and the y range covers the forecast band too.
 */
fun buildWidgetChart(
    readings: List<GlucoseReading>,
    nowMs: Long,
    widthPx: Float,
    heightPx: Float,
    overlays: ChartOverlays,
): WidgetChart {
    val from = nowMs - WIDGET_WINDOW_MS
    val ahead = overlays.forecast.orEmpty().filter { it.utcMs > nowMs && it.utcMs <= nowMs + WIDGET_FORECAST_MS }
    val inWindow = readings
        .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE && it.eventTime.utcEpochMs in from..nowMs }
        .sortedBy { it.eventTime.utcEpochMs }
    val maxMgDl = maxMgDlFor(
        inWindow.filter { it.status.isNumeric() }.map { it.value.mgDl } + ahead.map { it.highMgDl },
    )
    val scale = ChartScale(from, widgetWindowEndMs(nowMs, ahead.isNotEmpty()) - from, widthPx, heightPx, maxMgDl)
    return WidgetChart(
        strands = strandsOf(inWindow, scale),
        manualDots = inWindow
            .filter { it.source == SourceId.MANUAL && it.status.isNumeric() }
            .map { scale.px(it.eventTime.utcEpochMs, it.value.mgDl) },
        edgeMarkers = inWindow
            .filter { it.status == GlucosePlausibilityStatus.LO || it.status == GlucosePlausibilityStatus.HI }
            .map { ChartEdgeMarker(scale.x(it.eventTime.utcEpochMs), it.status == GlucosePlausibilityStatus.LO) },
        rangeBand = overlays.rangeBandMgDl?.let { (low, high) -> scale.y(high) to scale.y(low) },
        forecast = forecastGeometry(ahead, nowMs, scale),
    )
}

private class ChartScale(
    private val fromMs: Long,
    private val spanMs: Long,
    private val widthPx: Float,
    private val heightPx: Float,
    private val maxMgDl: Double,
) {
    fun x(utcMs: Long) = ((utcMs - fromMs).toDouble() / spanMs * widthPx).toFloat()

    fun y(mgDl: Double): Float {
        val clamped = mgDl.coerceIn(MIN_MG_DL, maxMgDl)
        return (heightPx - (clamped - MIN_MG_DL) / (maxMgDl - MIN_MG_DL) * heightPx).toFloat()
    }

    fun px(utcMs: Long, mgDl: Double) = ChartPx(x(utcMs), y(mgDl))
}

private fun strandsOf(inWindow: List<GlucoseReading>, scale: ChartScale): List<List<ChartPx>> {
    val line = inWindow.filter {
        (it.status == GlucosePlausibilityStatus.OK || it.status == GlucosePlausibilityStatus.OUT_OF_RANGE) &&
            it.source != SourceId.MANUAL
    }
    val strands = mutableListOf<List<ChartPx>>()
    val current = mutableListOf<ChartPx>()
    var lastMs = 0L
    for (reading in line) {
        val ms = reading.eventTime.utcEpochMs
        if (current.isNotEmpty() && ms - lastMs > WIDGET_GAP_LIMIT_MS) {
            strands += current.toList()
            current.clear()
        }
        current += scale.px(ms, reading.value.mgDl)
        lastMs = ms
    }
    if (current.isNotEmpty()) strands += current.toList()
    return strands
}

private fun forecastGeometry(ahead: List<WidgetForecastPoint>, nowMs: Long, scale: ChartScale): ForecastGeometry? {
    if (ahead.isEmpty()) return null
    return ForecastGeometry(
        line = ahead.map { scale.px(it.utcMs, it.mgDl) },
        band = ahead.map { scale.px(it.utcMs, it.highMgDl) } +
            ahead.asReversed().map { scale.px(it.utcMs, it.lowMgDl) },
        nowX = scale.x(nowMs),
    )
}

private fun GlucosePlausibilityStatus.isNumeric() =
    this == GlucosePlausibilityStatus.OK || this == GlucosePlausibilityStatus.OUT_OF_RANGE

private fun maxMgDlFor(values: List<Double>): Double {
    val highest = values.maxOrNull() ?: return DEFAULT_MAX_MG_DL
    var max = DEFAULT_MAX_MG_DL
    while (highest > max && max < MAX_MG_DL) max += Y_STEP_MG_DL
    return max
}
