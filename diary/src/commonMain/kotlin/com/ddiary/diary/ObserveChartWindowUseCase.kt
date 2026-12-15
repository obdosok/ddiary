package com.ddiary.diary

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Observes the standard-visible glucose readings of the chart window `[fromUtcEpochMs, toUtcEpochMs]`
 * inclusive, ordered by event time then id; `IMPLAUSIBLE` readings are excluded defensively and
 * `LO`/`HI`/`OUT_OF_RANGE` stay visible (docs/specs/0004-diary.md, UI spec 0006). Built on
 * [GlucoseRepository.observeReadingsFrom] so it stays reactive to writes.
 */
class ObserveChartWindowUseCase(private val repository: GlucoseRepository) {
    operator fun invoke(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<ChartWindow> =
        repository.observeReadingsFrom(fromUtcEpochMs).map { readings ->
            ChartWindow(
                readings
                    .filter {
                        it.status != GlucosePlausibilityStatus.IMPLAUSIBLE &&
                            it.eventTime.utcEpochMs in fromUtcEpochMs..toUtcEpochMs
                    }
                    .sortedWith(compareBy<GlucoseReading> { it.eventTime.utcEpochMs }.thenBy { it.id }),
            )
        }
}
