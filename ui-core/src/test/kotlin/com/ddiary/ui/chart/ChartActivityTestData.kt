package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityType

internal fun session(id: String, startUtcMs: Long, endUtcMs: Long) =
    ChartActivitySession(
        id = id,
        startUtcMs = startUtcMs,
        endUtcMs = endUtcMs,
        type = ActivityType.RUNNING,
        intensity = null,
        source = SourceId.HEALTH_CONNECT,
    )
