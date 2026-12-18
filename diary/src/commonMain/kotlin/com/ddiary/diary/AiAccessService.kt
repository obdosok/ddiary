package com.ddiary.diary

import com.ddiary.common.ApiKey
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import com.ddiary.common.TraceId
import com.ddiary.diary.AiSettings
import com.ddiary.diary.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * [AiAccess] over the saved [AiSettings] and the one key slot of the [SecureSecretStore]. A key that cannot
 * be read counts as "no key": the store has already logged why (T06.2), so nothing is logged twice here.
 */
class AiAccessService(
    private val settings: SettingsRepository,
    private val secrets: SecureSecretStore,
    private val clock: Clock,
    private val idGenerator: IdGenerator,
) : AiAccess {
    private val keyRevision = MutableStateFlow(0)

    override val keySaved: Flow<Boolean> = keyRevision.map { readKeyPresent() }

    override val availability: Flow<AiAvailability> =
        combine(settings.observeAiSettings(), keySaved, ::aiAvailability)

    override suspend fun saveKey(traceId: TraceId, key: ApiKey): SecretStoreResult<Unit> =
        secrets.put(traceId, SecretName.LLM_API_KEY, key).also { bumpOnSuccess(it) }

    override suspend fun removeKey(traceId: TraceId): SecretStoreResult<Unit> =
        secrets.delete(traceId, SecretName.LLM_API_KEY).also { bumpOnSuccess(it) }

    override suspend fun agreeToConsent(host: String): Boolean {
        if (aiHostOf(settings.observeAiSettings().first().baseUrl) != host) return false
        settings.setAiConsent(host, clock.nowUtcEpochMs())
        return true
    }

    override suspend fun withdrawConsent() = settings.clearAiConsent()

    private suspend fun readKeyPresent(): Boolean {
        val result = secrets.get(TraceId(idGenerator.nextId()), SecretName.LLM_API_KEY)
        return (result as? SecretStoreResult.Success)?.value != null
    }

    private fun bumpOnSuccess(result: SecretStoreResult<Unit>) {
        if (result is SecretStoreResult.Success) keyRevision.update { it + 1 }
    }
}

/** Set up needs provider, https host, model and key; consent must match the host. */
fun aiAvailability(settings: AiSettings, keySaved: Boolean): AiAvailability {
    val provider = AiProvider.fromCode(settings.provider)
    val host = aiHostOf(settings.baseUrl)
    return when {
        provider == null || host == null || settings.model.isNullOrBlank() || !keySaved -> AiAvailability.NotSetUp
        settings.consentHost == host -> AiAvailability.Ready
        else -> AiAvailability.NeedsConsent(provider.displayName(host), host)
    }
}
