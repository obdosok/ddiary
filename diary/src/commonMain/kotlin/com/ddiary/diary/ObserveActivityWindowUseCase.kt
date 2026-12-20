package com.ddiary.diary

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * Observes the samples whose minute lies in `[fromUtcMs, toUtcMs]` and the sessions overlapping it
 * (edges included).
 */
class ObserveActivityWindowUseCase(private val repository: ActivityRepository) {
    operator fun invoke(range: LongRange): Flow<ActivityWindow> =
        combine(
            repository.observeSamples(range.first, range.last),
            repository.observeSessions(range.first, range.last),
        ) { samples, sessions -> ActivityWindow(samples, sessions) }
}
