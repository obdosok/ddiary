package com.ddiary.ui.screen.settings

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import com.ddiary.common.TraceId
import com.ddiary.diary.AiAccessService
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first

internal class FakeSecretStore : SecureSecretStore {
    private val secrets = mutableMapOf<SecretName, ApiKey>()
    var failure: SecretStoreError? = null
    var thrown: Throwable? = null
    var putGate: CompletableDeferred<Unit>? = null
    var putCalls = 0
    var deleteGate: CompletableDeferred<Unit>? = null
    var deleteCalls = 0

    val storedKey: String? get() = secrets[SecretName.LLM_API_KEY]?.value

    override suspend fun put(traceId: TraceId, name: SecretName, value: ApiKey): SecretStoreResult<Unit> {
        putCalls += 1
        putGate?.await()
        thrown?.let { throw it }
        failure?.let { return SecretStoreResult.Failure(it) }
        secrets[name] = value
        return SecretStoreResult.Success(Unit)
    }

    override suspend fun get(traceId: TraceId, name: SecretName): SecretStoreResult<ApiKey?> =
        failure?.let { SecretStoreResult.Failure(it) } ?: SecretStoreResult.Success(secrets[name])

    override suspend fun delete(traceId: TraceId, name: SecretName): SecretStoreResult<Unit> {
        deleteCalls += 1
        deleteGate?.await()
        thrown?.let { throw it }
        failure?.let { return SecretStoreResult.Failure(it) }
        secrets.remove(name)
        return SecretStoreResult.Success(Unit)
    }
}

internal class AiHarness(
    val settings: SettingsFakeRepository = SettingsFakeRepository(),
    val secrets: FakeSecretStore = FakeSecretStore(),
    val logger: FakeLogger = FakeLogger(),
    val clock: FakeClock = FakeClock(1_000L),
) {
    val ids = FakeIdGenerator()
    val access = AiAccessService(settings, secrets, clock, ids)

    fun viewModel() = AiSettingsViewModel(settings, access, ids, clock, logger)
}

internal fun SettingsFakeRepository.snapshotConsentHost(): String? =
    kotlinx.coroutines.runBlocking { observeAiSettings().first().consentHost }
