package com.ddiary.ui.screen.history

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus

// Mirrors the automatic period read filter of GlucoseReading.sq for in-memory fakes.
internal fun List<GlucoseReading>.automaticSamplesBetween(
    fromUtcEpochMs: Long,
    toUtcEpochMs: Long,
): List<GlucoseSample> = filter {
    it.source != SourceId.MANUAL &&
        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
        it.eventTime.utcEpochMs >= fromUtcEpochMs &&
        it.eventTime.utcEpochMs < toUtcEpochMs
}
    .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
    .map { GlucoseSample(it.eventTime.utcEpochMs, it.eventTime.utcOffsetSeconds, it.value, it.status) }
