package com.ddiary.ui.chart

/** Sleep of the loaded chart range; the strip is absent when it is [isEmpty]. */
data class ChartSleepData(val sessions: List<ChartSleepSession> = emptyList()) {
    val isEmpty: Boolean get() = sessions.isEmpty()
}
