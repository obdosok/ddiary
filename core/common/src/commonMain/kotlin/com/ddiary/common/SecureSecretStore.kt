package com.ddiary.common

/**
 * Platform-secured storage for BYO secrets (spec 7.4). A secret that can no longer be decrypted
 * reads as `null` ("no key"), not as a failure (T06.2). Each call carries the caller's [TraceId] (ADR 0008).
 */
interface SecureSecretStore {
    suspend fun put(traceId: TraceId, name: SecretName, value: ApiKey): SecretStoreResult<Unit>

    suspend fun get(traceId: TraceId, name: SecretName): SecretStoreResult<ApiKey?>

    suspend fun delete(traceId: TraceId, name: SecretName): SecretStoreResult<Unit>
}
