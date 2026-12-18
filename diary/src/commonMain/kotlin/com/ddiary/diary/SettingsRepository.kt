package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the Level A settings, implemented by `:core:data` (ADR 0007): display unit
 * optional NFC default injection site, and the AI provider and consent; each write leaves the other columns untouched.
 */
interface SettingsRepository {
    fun observeDisplayUnit(): Flow<DisplayUnit>

    suspend fun setDisplayUnit(unit: DisplayUnit)

    fun observeDefaultInjectionSite(): Flow<InjectionSite?>

    suspend fun setDefaultInjectionSite(site: InjectionSite?)

    fun observeAiSettings(): Flow<AiSettings>

    /** Stores the provider code, base URL and model together; consent is left untouched. */
    suspend fun setAiProvider(provider: String?, baseUrl: String?, model: String?)

    suspend fun setAiConsent(host: String, atMs: Long)

    /** Clears the consent host and time; the provider choice is left untouched. */
    suspend fun clearAiConsent()
}
