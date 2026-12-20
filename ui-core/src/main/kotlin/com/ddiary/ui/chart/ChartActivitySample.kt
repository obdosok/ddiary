package com.ddiary.ui.chart

import com.ddiary.domain.activity.ActivityMetric

/** One per-minute activity value of the loaded range (UI spec 0018 "Activity band"). */
data class ChartActivitySample(
    val metric: ActivityMetric,
    val utcMs: Long,
    val value: Double,
)
