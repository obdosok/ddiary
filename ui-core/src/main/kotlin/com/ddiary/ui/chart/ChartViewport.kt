package com.ddiary.ui.chart

import kotlin.math.roundToLong

private const val MILLIS_PER_HOUR = 3_600_000L
private const val MIN_SPAN_MS = MILLIS_PER_HOUR
private val MAX_SPAN_MS = ChartSpan.THREE_DAYS.millis
private const val ZERO_FRACTION = 0.0
private const val ONE_FRACTION = 1.0
private const val HALF_DIVISOR = 2L

/** Visible time window of the glucose chart (UI spec 0006; docs/specs/0006-ui-core.md). */
data class ChartViewport(val startUtcMs: Long, val endUtcMs: Long) {
    init {
        require(endUtcMs > startUtcMs) { "Viewport end must be after its start" }
    }

    val spanMillis: Long
        get() = endUtcMs - startUtcMs

    /** Shifts the window by [deltaMs] (positive later), stopping at the loaded range bounds. */
    fun panBy(deltaMs: Long, nowUtcMs: Long): ChartViewport =
        panBy(deltaMs, ChartLoadedRange.endingAt(nowUtcMs, MAX_SPAN_MS))

    /** Shifts the window by [deltaMs] (positive later), stopping at [loadedRange]. */
    fun panBy(deltaMs: Long, loadedRange: ChartLoadedRange): ChartViewport {
        val span = spanMillis.coerceIn(MIN_SPAN_MS, MAX_SPAN_MS)
        return clampToLoadedRange(startUtcMs + deltaMs, span, loadedRange)
    }

    /**
     * Scales the span by [factor] (below 1 zooms in) while keeping [anchorUtcMs] at the same
     * position in the window; the span stays between 1 h and 3 d and within the loaded range.
     */
    fun zoomBy(factor: Double, anchorUtcMs: Long, nowUtcMs: Long): ChartViewport =
        zoomBy(factor, anchorUtcMs, ChartLoadedRange.endingAt(nowUtcMs, MAX_SPAN_MS))

    /** Scales the span by [factor] while keeping [anchorUtcMs] fixed and staying in [loadedRange]. */
    fun zoomBy(factor: Double, anchorUtcMs: Long, loadedRange: ChartLoadedRange): ChartViewport {
        require(factor.isFinite() && factor > 0.0) { "Zoom factor must be positive and finite" }
        val span = spanMillis.coerceIn(MIN_SPAN_MS, MAX_SPAN_MS)
        val anchorFraction = ((anchorUtcMs - startUtcMs).toDouble() / span)
            .coerceIn(ZERO_FRACTION, ONE_FRACTION)
        val newSpan = (span * factor)
            .coerceIn(MIN_SPAN_MS.toDouble(), MAX_SPAN_MS.toDouble())
            .roundToLong()
        val newStart = anchorUtcMs - (anchorFraction * newSpan).roundToLong()
        return clampToLoadedRange(newStart, newSpan, loadedRange)
    }

    companion object {
        /** A chip sets the span and returns the window to now (UI spec 0006). */
        fun endingAt(nowUtcMs: Long, span: ChartSpan): ChartViewport =
            endingAt(nowUtcMs, span.millis)

        /** Ends the window at now with an arbitrary visible span (for example after a zoom). */
        fun endingAt(nowUtcMs: Long, spanMillis: Long): ChartViewport =
            ChartViewport(startUtcMs = nowUtcMs - spanMillis, endUtcMs = nowUtcMs)

        /** A jumped day shows its whole local day (UI spec 0006). */
        fun day(dayStartUtcMs: Long, dayEndUtcMs: Long): ChartViewport =
            ChartViewport(startUtcMs = dayStartUtcMs, endUtcMs = dayEndUtcMs)

        /** Centres a window of [spanMs] on [utcMs] and clamps it to [loadedRange] when given. */
        fun centredOn(
            utcMs: Long,
            spanMs: Long,
            loadedRange: ChartLoadedRange? = null,
        ): ChartViewport {
            val span = spanMs.coerceIn(MIN_SPAN_MS, MAX_SPAN_MS)
            val start = utcMs - span / HALF_DIVISOR
            val centred = ChartViewport(startUtcMs = start, endUtcMs = start + span)
            return if (loadedRange == null) centred else centred.panBy(deltaMs = 0L, loadedRange = loadedRange)
        }

        private fun clampToLoadedRange(
            startUtcMs: Long,
            spanMs: Long,
            loadedRange: ChartLoadedRange,
        ): ChartViewport {
            val latestStartUtcMs = (loadedRange.toUtcMs - spanMs).coerceAtLeast(loadedRange.fromUtcMs)
            val start = startUtcMs.coerceIn(loadedRange.fromUtcMs, latestStartUtcMs)
            return ChartViewport(startUtcMs = start, endUtcMs = start + spanMs)
        }
    }
}
