package com.ddiary.diary

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for the Level A settings, implemented by `:core:data` (ADR 0007): display unit
 * optional NFC default injection site, the AI provider and consent, and the air-shot window; each
 * write leaves the other columns untouched.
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

    /** The air-shot detection window in minutes (1, 2, 3, or 5; 2 by default). */
    fun observeAirShotWindowMinutes(): Flow<Int>

    /** Persists the air-shot window minutes; values outside 1, 2, 3, 5 are rejected by storage. */
    suspend fun setAirShotWindowMinutes(minutes: Int)
}
