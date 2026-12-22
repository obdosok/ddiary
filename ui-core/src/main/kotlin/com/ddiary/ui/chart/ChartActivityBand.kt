package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MILLIS_PER_MINUTE = 60_000L
internal const val CHART_ACTIVITY_GAP_LIMIT_MS = 5 * MILLIS_PER_MINUTE
internal const val CHART_ACTIVITY_BAND_HEIGHT_DP = 40
internal const val CHART_ACTIVITY_TOUCH_DP = 48
private const val HALF = 2f

/** Fixed value scales of the band; values outside are clamped to the edge (UI spec 0018). */
internal enum class ChartActivityScale(val min: Double, val max: Double, val metric: ActivityMetric) {
    HEART_RATE(min = 40.0, max = 180.0, metric = ActivityMetric.HEART_RATE),
    STEPS(min = 0.0, max = 160.0, metric = ActivityMetric.STEPS),
    ;

    /** 0 at the band bottom, 1 at its top. */
    fun fractionOf(value: Double): Float = ((value.coerceIn(min, max) - min) / (max - min)).toFloat()
}

/** A line point in band space: x as a fraction of the plot width, y as a fraction of the band height. */
internal data class ChartActivityLinePoint(val xFraction: Float, val yFraction: Float)

/** A session clipped to the viewport, with its start and end as fractions of the plot width. */
internal data class ChartActivitySpan(
    val session: ChartActivitySession,
    val startFraction: Float,
    val endFraction: Float,
)

/** Everything the band painter and its accessibility text need for one viewport. */
internal data class ChartActivityBandState(
    val scale: ChartActivityScale,
    val strands: List<List<ChartActivityLinePoint>>,
    val spans: List<ChartActivitySpan>,
    val lowestValue: Int?,
    val highestValue: Int?,
    val stepsStrip: List<ChartActivityStepBin> = emptyList(),
) {
    val highestStepsMean: Int? get() = stepsStrip.maxOfOrNull { it.mean }
}

/**
 * The band of the viewport, or `null` when the loaded range holds no activity at all. Heart rate
 * is drawn when the visible window holds any; otherwise steps; never both lines (UI spec 0018).
 * The steps strip comes with the heart rate line only.
 */
internal fun chartActivityBand(data: ChartActivityData, viewport: ChartViewport): ChartActivityBandState? {
    if (data.isEmpty) return null
    val visible = data.samples.filter { it.utcMs in viewport.startUtcMs..viewport.endUtcMs }
    val heartRate = visible.filter { it.metric == ActivityMetric.HEART_RATE }
    val scale = when {
        heartRate.isNotEmpty() -> ChartActivityScale.HEART_RATE
        visible.any { it.metric == ActivityMetric.STEPS } -> ChartActivityScale.STEPS
        else -> ChartActivityScale.HEART_RATE
    }
    val drawn = visible.filter { it.metric == scale.metric }.sortedBy { it.utcMs }
    return ChartActivityBandState(
        scale = scale,
        strands = chartActivityStrands(drawn, scale, viewport),
        spans = chartActivitySpans(data.sessions, viewport),
        lowestValue = drawn.minOfOrNull { it.value }?.roundToInt(),
        highestValue = drawn.maxOfOrNull { it.value }?.roundToInt(),
        stepsStrip = if (scale == ChartActivityScale.HEART_RATE && heartRate.isNotEmpty()) {
            chartActivityStepBins(chartActivityStepMeans(data.samples), viewport)
        } else {
            emptyList()
        },
    )
}

/** Splits where two consecutive points are more than 5 minutes apart; exactly 5 stays joined. */
private fun chartActivityStrands(
    samples: List<ChartActivitySample>,
    scale: ChartActivityScale,
    viewport: ChartViewport,
): List<List<ChartActivityLinePoint>> {
    val strands = mutableListOf<List<ChartActivityLinePoint>>()
    var current = mutableListOf<ChartActivityLinePoint>()
    var previous: ChartActivitySample? = null
    for (sample in samples) {
        if (previous != null && sample.utcMs - previous.utcMs > CHART_ACTIVITY_GAP_LIMIT_MS) {
            strands += current
            current = mutableListOf()
        }
        current += ChartActivityLinePoint(
            xFraction = chartXFor(sample.utcMs, viewport, 1f),
            yFraction = scale.fractionOf(sample.value),
        )
        previous = sample
    }
    if (current.isNotEmpty()) strands += current
    return strands
}

private fun chartActivitySpans(
    sessions: List<ChartActivitySession>,
    viewport: ChartViewport,
): List<ChartActivitySpan> = sessions
    .filter { it.endUtcMs > viewport.startUtcMs && it.startUtcMs < viewport.endUtcMs }
    .sortedWith(compareBy<ChartActivitySession> { it.startUtcMs }.thenBy { it.id })
    .map { session ->
        ChartActivitySpan(
            session = session,
            startFraction = chartXFor(session.startUtcMs.coerceAtLeast(viewport.startUtcMs), viewport, 1f),
            endFraction = chartXFor(session.endUtcMs.coerceAtMost(viewport.endUtcMs), viewport, 1f),
        )
    }

/** The strip's plot-space size: plot width, top edge (the plot's bottom) and the touch-area height. */
internal data class ChartActivityStrip(val plotWidth: Float, val top: Float, val touchPx: Float)

/**
 * Spans whose touch area holds the plot-space point. The area starts at the band top (it never
 * reaches into the plot, so glucose and record markers keep their taps), is [touchPx] tall, and
 * is at least [touchPx] wide around the span's centre.
 */
internal fun chartActivitySpanHits(
    band: ChartActivityBandState,
    strip: ChartActivityStrip,
    x: Float,
    y: Float,
): List<ChartActivitySpan> {
    if (y < strip.top || y > strip.top + strip.touchPx) return emptyList()
    return band.spans.filter { span ->
        val start = span.startFraction * strip.plotWidth
        val end = span.endFraction * strip.plotWidth
        val half = maxOf((end - start) / HALF, strip.touchPx / HALF)
        abs(x - (start + end) / HALF) <= half
    }
}
