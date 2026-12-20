package com.ddiary.diary

import com.ddiary.domain.sleep.SleepSession
import kotlinx.coroutines.flow.Flow

/** Observes the sleep sessions overlapping `[range.first, range.last]` (edges included), never interpreted. */
class ObserveSleepWindowUseCase(private val repository: SleepRepository) {
    operator fun invoke(range: LongRange): Flow<List<SleepSession>> =
        repository.observeSessions(range.first, range.last)
}
