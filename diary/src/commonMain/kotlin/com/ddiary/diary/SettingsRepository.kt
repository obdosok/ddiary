package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the Level A user settings, implemented by `:core:data` (ADR 0007;
 * docs/specs/0004-diary.md, UI spec 0005): the display unit and the optional NFC default injection
 * site. Each write leaves the other column untouched. The basal schedule is observed and saved
 * through [BasalScheduleRepository].
 */
interface SettingsRepository {
    fun observeDisplayUnit(): Flow<DisplayUnit>

    suspend fun setDisplayUnit(unit: DisplayUnit)

    fun observeDefaultInjectionSite(): Flow<InjectionSite?>

    suspend fun setDefaultInjectionSite(site: InjectionSite?)
}
