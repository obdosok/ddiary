package com.ddiary.ui.chart

import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan

internal fun sleepSession(
    id: String,
    startUtcMs: Long,
    endUtcMs: Long,
    stages: List<SleepStageSpan> = emptyList(),
    source: SourceId = SourceId.HEALTH_CONNECT,
) = ChartSleepSession(id, startUtcMs, endUtcMs, stages, source)

internal fun stageSpan(stage: SleepStage, startUtcMs: Long, endUtcMs: Long) =
    SleepStageSpan(stage, startUtcMs, endUtcMs)
