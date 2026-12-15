package com.ddiary.ui.chart

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue

/**
 * Renderable glucose point with its own offset and source-channel strand (UI spec 0006).
 * [isManual] marks fingersticks, which are drawn as markers and never join a chart line.
 */
data class ChartPoint(
    val utcMs: Long,
    val offsetSeconds: Int,
    val value: GlucoseValue,
    val status: GlucosePlausibilityStatus,
    val strand: String,
    val isManual: Boolean = false,
) {
    companion object {
        fun from(reading: GlucoseReading): ChartPoint = ChartPoint(
            utcMs = reading.eventTime.utcEpochMs,
            offsetSeconds = reading.eventTime.utcOffsetSeconds,
            value = reading.value,
            status = reading.status,
            // Until stream A adds `sourceChannel` to the glucose domain model
            // (docs/specs/0005-ingestion-and-platform.md), the strand key is the source id; the line
            // connects one channel only (D142; docs/specs/ui/0006-glucose-chart.md).
            strand = reading.source.value,
            isManual = reading.source == SourceId.MANUAL,
        )
    }
}
