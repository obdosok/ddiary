package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Read entry point for UI and read surfaces; ordering and visibility stay the repository port's contract
 * (docs/specs/0004-diary.md).
 */
class ObserveGlucoseReadingsUseCase(private val repository: GlucoseRepository) {
    operator fun invoke(): Flow<List<GlucoseReading>> = repository.observeReadings()
}
