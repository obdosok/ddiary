package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the basal reminder schedule, implemented by `:core:data` (ADR 0007). A
 * `null` schedule means Off (UI spec 0005; docs/specs/0004-diary.md).
 */
interface BasalScheduleRepository {
    fun observeSchedule(): Flow<BasalSchedule?>

    suspend fun save(schedule: BasalSchedule?)
}
