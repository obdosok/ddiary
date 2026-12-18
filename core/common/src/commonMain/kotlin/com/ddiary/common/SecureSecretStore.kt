package com.ddiary.common

/**
 * Platform-secured storage for BYO secrets (spec 7.4). A secret that can no longer be decrypted
 * reads as `null` ("no key"), not as a failure (T06.2).
 */
interface SecureSecretStore {
    suspend fun put(name: SecretName, value: ApiKey): SecretStoreResult<Unit>

    suspend fun get(name: SecretName): SecretStoreResult<ApiKey?>

    suspend fun delete(name: SecretName): SecretStoreResult<Unit>
}
