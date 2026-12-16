package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Bounded read entry point for the chart stream's reading header; visibility and ordering stay the
 * repository port's contract (docs/specs/0004-diary.md, UI spec 0006).
 */
class ObserveLatestReadingUseCase(private val repository: GlucoseRepository) {
    operator fun invoke(): Flow<GlucoseReading?> = repository.observeLatestReading()
}
