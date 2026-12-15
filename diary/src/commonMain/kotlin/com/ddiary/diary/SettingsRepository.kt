package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the Level A user settings, implemented by `:core:data` (ADR 0007;
 * docs/specs/0004-diary.md, UI spec 0005). Only the display unit is exposed until later tasks add
 * the default injection site and the basal schedule.
 */
interface SettingsRepository {
    fun observeDisplayUnit(): Flow<DisplayUnit>

    suspend fun setDisplayUnit(unit: DisplayUnit)
}
