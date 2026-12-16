package com.ddiary.ui.chart

/** Inclusive-start, exclusive-end range of days loaded into the chart (UI spec 0006). */
data class ChartLoadedRange(val fromUtcMs: Long, val toUtcMs: Long) {
    init {
        require(toUtcMs > fromUtcMs) { "Loaded range must have a positive length" }
    }

    val spanMillis: Long
        get() = toUtcMs - fromUtcMs

    companion object {
        fun endingAt(nowUtcMs: Long, spanMillis: Long): ChartLoadedRange =
            ChartLoadedRange(fromUtcMs = nowUtcMs - spanMillis, toUtcMs = nowUtcMs)
    }
}
