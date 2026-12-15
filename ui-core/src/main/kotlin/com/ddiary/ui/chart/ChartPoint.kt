package com.ddiary.ui.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/** Renderable glucose point with its own offset and source-channel strand (UI spec 0006). */
data class ChartPoint(
    val utcMs: Long,
    val offsetSeconds: Int,
    val value: GlucoseValue,
    val status: GlucosePlausibilityStatus,
    val strand: String,
) {
    companion object {
        fun from(reading: GlucoseReading): ChartPoint = ChartPoint(
            utcMs = reading.eventTime.utcEpochMs,
            offsetSeconds = reading.eventTime.utcOffsetSeconds,
            value = reading.value,
            status = reading.status,
            // The source channel is not in the domain yet; stream A adds it. The line connects one
            // channel only (D142; docs/specs/ui/0006-glucose-chart.md).
            strand = reading.source.value,
        )
    }
}
