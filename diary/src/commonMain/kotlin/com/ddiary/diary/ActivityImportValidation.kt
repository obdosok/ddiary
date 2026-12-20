package com.ddiary.diary

import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent

private const val MS_PER_MINUTE = 60_000L
private const val MIN_HEART_RATE_BPM = 20.0
private const val MAX_HEART_RATE_BPM = 250.0
private const val MAX_STEPS_PER_MINUTE = 300.0
private const val MAX_IMPORTED_SESSION_MS = 24 * 60 * MS_PER_MINUTE

/** Import plausibility of a sample (docs/specs/0004-diary.md section 12); the future bound is the caller's. */
internal fun ActivitySourceEvent.Sample.isPlausible(): Boolean {
    val minute = minuteStart.utcEpochMs
    val finite = value.isFinite() && value >= 0.0
    val inBounds = when (metric) {
        ActivityMetric.HEART_RATE -> value in MIN_HEART_RATE_BPM..MAX_HEART_RATE_BPM
        ActivityMetric.STEPS -> value <= MAX_STEPS_PER_MINUTE
    }
    return minute > 0 && minute % MS_PER_MINUTE == 0L && finite && inBounds
}

/** An imported session must end after it starts and last at most 24 hours. */
internal fun ActivitySourceEvent.Session.hasValidBounds(): Boolean =
    endUtcMs - start.utcEpochMs in 1..MAX_IMPORTED_SESSION_MS
