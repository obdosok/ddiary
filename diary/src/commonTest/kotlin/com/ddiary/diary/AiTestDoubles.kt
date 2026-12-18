package com.ddiary.diary

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import com.ddiary.common.TraceId

internal class FakeSecretStore : SecureSecretStore {
    private val secrets = mutableMapOf<SecretName, ApiKey>()
    var failure: SecretStoreError? = null

    override suspend fun put(traceId: TraceId, name: SecretName, value: ApiKey): SecretStoreResult<Unit> {
        failure?.let { return SecretStoreResult.Failure(it) }
        secrets[name] = value
        return SecretStoreResult.Success(Unit)
    }

    override suspend fun get(traceId: TraceId, name: SecretName): SecretStoreResult<ApiKey?> =
        failure?.let { SecretStoreResult.Failure(it) } ?: SecretStoreResult.Success(secrets[name])

    override suspend fun delete(traceId: TraceId, name: SecretName): SecretStoreResult<Unit> {
        failure?.let { return SecretStoreResult.Failure(it) }
        secrets.remove(name)
        return SecretStoreResult.Success(Unit)
    }
}

internal class AiHarness(
    val settings: FakeSettingsRepository = FakeSettingsRepository(),
    val secrets: FakeSecretStore = FakeSecretStore(),
    val clock: FakeClock = FakeClock(1_000L),
) {
    val access = AiAccessService(settings, secrets, clock, SequentialIdGenerator())
}
