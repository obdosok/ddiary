package com.ddiary.ui.chart

/** Visible time window of the glucose chart (UI spec 0006; docs/specs/0006-ui-core.md). */
data class ChartViewport(val startUtcMs: Long, val endUtcMs: Long) {
    init {
        require(endUtcMs > startUtcMs) { "Viewport end must be after its start" }
    }

    val spanMillis: Long
        get() = endUtcMs - startUtcMs

    companion object {
        /** A chip sets the span and returns the window to now (UI spec 0006). */
        fun endingAt(nowUtcMs: Long, span: ChartSpan): ChartViewport =
            ChartViewport(startUtcMs = nowUtcMs - span.millis, endUtcMs = nowUtcMs)
    }
}
