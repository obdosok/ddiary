package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepStageSpan

/** One sleep session of the loaded range, as drawn and described by the strip (UI spec 0018 "Sleep strip"). */
data class ChartSleepSession(
    val id: String,
    val startUtcMs: Long,
    val endUtcMs: Long,
    val stages: List<SleepStageSpan>,
    val source: SourceId,
)
