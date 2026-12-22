package com.ddiary.ingest.healthconnect

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
import com.ddiary.domain.sleep.SleepSourceEvent

// SleepSessionRecord.STAGE_TYPE_* values; the SDK is not needed to map them in tests.
private const val STAGE_AWAKE = 1
private const val STAGE_SLEEPING = 2
private const val STAGE_OUT_OF_BED = 3
private const val STAGE_LIGHT = 4
private const val STAGE_DEEP = 5
private const val STAGE_REM = 6
private const val STAGE_AWAKE_IN_BED = 7

/** Unknown and future codes become [SleepStage.UNKNOWN]; awake in bed is awake (no separate stage). */
internal fun mapSleepStage(code: Int): SleepStage = when (code) {
    STAGE_AWAKE, STAGE_AWAKE_IN_BED -> SleepStage.AWAKE
    STAGE_SLEEPING -> SleepStage.SLEEPING
    STAGE_OUT_OF_BED -> SleepStage.OUT_OF_BED
    STAGE_LIGHT -> SleepStage.LIGHT
    STAGE_DEEP -> SleepStage.DEEP
    STAGE_REM -> SleepStage.REM
    else -> SleepStage.UNKNOWN
}

/**
 * Clips spans to the session, drops empty ones and overlaps (the earlier span wins), so the domain
 * checks of `SleepSession.stagesFit` hold and one bad record never fails a page.
 */
internal fun sanitizeStages(session: HcSleepSession): List<SleepStageSpan> {
    val spans = ArrayList<SleepStageSpan>()
    var previousEnd = Long.MIN_VALUE
    for (stage in session.stages.sortedBy { it.startMs }) {
        val start = maxOf(stage.startMs, session.startMs)
        val end = minOf(stage.endMs, session.endMs)
        if (end <= start || stage.startMs < previousEnd) continue
        spans += SleepStageSpan(mapSleepStage(stage.hcStageCode), start, end)
        previousEnd = end
    }
    return spans
}

internal fun sleepEvent(session: HcSleepSession): SleepSourceEvent.Session = SleepSourceEvent.Session(
    source = SourceId.HEALTH_CONNECT,
    externalId = session.id,
    start = EventTime(session.startMs, session.startOffsetSeconds),
    endUtcMs = session.endMs,
    stages = sanitizeStages(session),
)
