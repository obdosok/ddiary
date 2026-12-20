package com.ddiary.diary

import com.ddiary.domain.sleep.SleepSession
import com.ddiary.domain.sleep.SleepSourceEvent

private const val MS_PER_MINUTE = 60_000L
private const val MAX_IMPORTED_SESSION_MS = 24 * 60 * MS_PER_MINUTE

/**
 * An imported session must end after it starts, last at most 24 hours and carry stages inside it,
 * ordered and not overlapping (docs/specs/0004-diary.md section 13).
 */
internal fun SleepSourceEvent.Session.hasValidBounds(): Boolean =
    endUtcMs - start.utcEpochMs in 1..MAX_IMPORTED_SESSION_MS &&
        SleepSession.stagesFit(start.utcEpochMs, endUtcMs, stages)
