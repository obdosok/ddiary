package com.ddiary.diary

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val ONE_MILLISECOND = 1L

/**
 * Observes the standard-visible glucose readings of the chart window `[fromUtcEpochMs, toUtcEpochMs]`
 * inclusive, ordered by event time then id; `IMPLAUSIBLE` readings are excluded defensively and
 * `LO`/`HI`/`OUT_OF_RANGE` stay visible (docs/specs/0004-diary.md, UI spec 0006). Built on the
 * bounded [GlucoseRepository.observeReadingsBetween] read, whose exclusive upper bound is shifted
 * by one millisecond (clamped at [Long.MAX_VALUE]) to keep the inclusive contract.
 */
class ObserveChartWindowUseCase(private val repository: GlucoseRepository) {
    operator fun invoke(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<ChartWindow> {
        val exclusiveTo = if (toUtcEpochMs == Long.MAX_VALUE) Long.MAX_VALUE else toUtcEpochMs + ONE_MILLISECOND
        return repository.observeReadingsBetween(fromUtcEpochMs, exclusiveTo).map { readings ->
            ChartWindow(
                readings
                    .filter { it.status != GlucosePlausibilityStatus.IMPLAUSIBLE }
                    .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
            )
        }
    }
}
