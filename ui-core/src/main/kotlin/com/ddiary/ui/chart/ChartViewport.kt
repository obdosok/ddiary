package com.ddiary.ui.chart

import kotlin.math.roundToLong

private const val MILLIS_PER_HOUR = 3_600_000L
private const val MIN_SPAN_MS = MILLIS_PER_HOUR
private val MAX_SPAN_MS = ChartSpan.THREE_DAYS.millis
private const val ZERO_FRACTION = 0.0
private const val ONE_FRACTION = 1.0

/** Visible time window of the glucose chart (UI spec 0006; docs/specs/0006-ui-core.md). */
data class ChartViewport(val startUtcMs: Long, val endUtcMs: Long) {
    init {
        require(endUtcMs > startUtcMs) { "Viewport end must be after its start" }
    }

    val spanMillis: Long
        get() = endUtcMs - startUtcMs

    /** Shifts the window by [deltaMs] (positive later), stopping at the loaded range bounds. */
    fun panBy(deltaMs: Long, nowUtcMs: Long): ChartViewport {
        val span = spanMillis.coerceIn(MIN_SPAN_MS, MAX_SPAN_MS)
        return clampToLoadedRange(startUtcMs + deltaMs, span, nowUtcMs)
    }

    /**
     * Scales the span by [factor] (below 1 zooms in) while keeping [anchorUtcMs] at the same
     * position in the window; the span stays between 1 h and 3 d and within the loaded range.
     */
    fun zoomBy(factor: Double, anchorUtcMs: Long, nowUtcMs: Long): ChartViewport {
        require(factor.isFinite() && factor > 0.0) { "Zoom factor must be positive and finite" }
        val span = spanMillis.coerceIn(MIN_SPAN_MS, MAX_SPAN_MS)
        val anchorFraction = ((anchorUtcMs - startUtcMs).toDouble() / span)
            .coerceIn(ZERO_FRACTION, ONE_FRACTION)
        val newSpan = (span * factor)
            .coerceIn(MIN_SPAN_MS.toDouble(), MAX_SPAN_MS.toDouble())
            .roundToLong()
        val newStart = anchorUtcMs - (anchorFraction * newSpan).roundToLong()
        return clampToLoadedRange(newStart, newSpan, nowUtcMs)
    }

    companion object {
        /** A chip sets the span and returns the window to now (UI spec 0006). */
        fun endingAt(nowUtcMs: Long, span: ChartSpan): ChartViewport =
            endingAt(nowUtcMs, span.millis)

        /** Ends the window at now with an arbitrary visible span (for example after a zoom). */
        fun endingAt(nowUtcMs: Long, spanMillis: Long): ChartViewport =
            ChartViewport(startUtcMs = nowUtcMs - spanMillis, endUtcMs = nowUtcMs)

        private fun clampToLoadedRange(startUtcMs: Long, spanMs: Long, nowUtcMs: Long): ChartViewport {
            val oldestStartUtcMs = nowUtcMs - MAX_SPAN_MS
            val latestStartUtcMs = nowUtcMs - spanMs
            val start = startUtcMs.coerceIn(oldestStartUtcMs, latestStartUtcMs)
            return ChartViewport(startUtcMs = start, endUtcMs = start + spanMs)
        }
    }
}
