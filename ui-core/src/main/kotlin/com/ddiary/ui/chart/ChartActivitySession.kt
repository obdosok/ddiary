package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

/** One activity session of the loaded range, as drawn and described by the band. */
data class ChartActivitySession(
    val id: String,
    val startUtcMs: Long,
    val endUtcMs: Long,
    val type: ActivityType,
    val intensity: ActivityIntensity?,
    val source: SourceId,
) {
    val isManual: Boolean get() = source == SourceId.MANUAL
}
