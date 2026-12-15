package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Read entry point for the basal reminder schedule; the repository port owns persistence and
 * emits `null` when the schedule is Off (UI spec 0005; docs/specs/0004-diary.md).
 */
class ObserveBasalScheduleUseCase(private val repository: BasalScheduleRepository) {
    operator fun invoke(): Flow<BasalSchedule?> = repository.observeSchedule()
}
