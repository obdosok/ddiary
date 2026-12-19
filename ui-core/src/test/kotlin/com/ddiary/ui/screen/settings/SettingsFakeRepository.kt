package com.ddiary.ui.screen.settings

import com.ddiary.diary.AiSettings
import com.ddiary.diary.SettingsRepository
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

internal class SettingsFakeRepository(initial: DisplayUnit = DisplayUnit.MG_DL) : SettingsRepository {
    val saved = mutableListOf<DisplayUnit>()
    val savedSites = mutableListOf<InjectionSite?>()
    var failure: Throwable? = null
    var observeUnitFailure: Throwable? = null
    var aiFailure: Throwable? = null
    var aiObserveFailure: Throwable? = null
    var clearConsentGate: CompletableDeferred<Unit>? = null
    var clearConsentCalls = 0
    private val unit = MutableStateFlow(initial)
    private val defaultSite = MutableStateFlow<InjectionSite?>(null)

    override fun observeDisplayUnit(): Flow<DisplayUnit> =
        observeUnitFailure?.let { failure -> flow { throw failure } } ?: unit.asStateFlow()

    override suspend fun setDisplayUnit(unit: DisplayUnit) {
        failure?.let { throw it }
        saved += unit
        this.unit.value = unit
    }

    override fun observeDefaultInjectionSite(): Flow<InjectionSite?> = defaultSite.asStateFlow()

    override suspend fun setDefaultInjectionSite(site: InjectionSite?) {
        failure?.let { throw it }
        savedSites += site
        defaultSite.value = site
    }

    private val aiSettings = MutableStateFlow(AiSettings())

    override fun observeAiSettings(): Flow<AiSettings> =
        aiObserveFailure?.let { failure -> flow { throw failure } } ?: aiSettings

    override suspend fun setAiProvider(provider: String?, baseUrl: String?, model: String?) {
        aiFailure?.let { throw it }
        aiSettings.value = aiSettings.value.copy(provider = provider, baseUrl = baseUrl, model = model)
    }

    override suspend fun setAiConsent(host: String, atMs: Long) {
        aiFailure?.let { throw it }
        aiSettings.value = aiSettings.value.copy(consentHost = host, consentAtMs = atMs)
    }

    override suspend fun clearAiConsent() {
        clearConsentCalls += 1
        clearConsentGate?.await()
        aiFailure?.let { throw it }
        aiSettings.value = aiSettings.value.copy(consentHost = null, consentAtMs = null)
    }

    val savedAirShotWindows = mutableListOf<Int>()
    private val airShotWindow = MutableStateFlow(2)

    override fun observeAirShotWindowMinutes(): Flow<Int> = airShotWindow.asStateFlow()

    override suspend fun setAirShotWindowMinutes(minutes: Int) {
        failure?.let { throw it }
        savedAirShotWindows += minutes
        airShotWindow.value = minutes
    }
}
