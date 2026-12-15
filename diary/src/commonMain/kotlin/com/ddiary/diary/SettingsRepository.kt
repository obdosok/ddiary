package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the Level A settings, implemented by `:core:data` (ADR 0007): display unit
 * and optional NFC default injection site; each write leaves the other column untouched.
 */
interface SettingsRepository {
    fun observeDisplayUnit(): Flow<DisplayUnit>

    suspend fun setDisplayUnit(unit: DisplayUnit)

    fun observeDefaultInjectionSite(): Flow<InjectionSite?>

    suspend fun setDefaultInjectionSite(site: InjectionSite?)
}
