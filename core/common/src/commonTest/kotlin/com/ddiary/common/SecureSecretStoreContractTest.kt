package com.ddiary.common

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SecureSecretStoreContractTest {
    private val store = FakeSecureSecretStore()
    private val key = ApiKey("sk-test-123")
    private val trace = TraceId("trace-1")

    @Test
    fun getOfMissingSecretIsSuccessNull() = runTest {
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
    }

    @Test
    fun putThenGetReturnsTheValue() = runTest {
        assertEquals(SecretStoreResult.Success(Unit), store.put(trace, SecretName.LLM_API_KEY, key))
        assertEquals(SecretStoreResult.Success<ApiKey?>(key), store.get(trace, SecretName.LLM_API_KEY))
    }

    @Test
    fun putOverwritesThePreviousValue() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        val newer = ApiKey("sk-test-456")
        store.put(trace, SecretName.LLM_API_KEY, newer)
        assertEquals(SecretStoreResult.Success<ApiKey?>(newer), store.get(trace, SecretName.LLM_API_KEY))
    }

    @Test
    fun deleteRemovesTheValueAndIsIdempotent() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        assertEquals(SecretStoreResult.Success(Unit), store.delete(trace, SecretName.LLM_API_KEY))
        assertEquals(SecretStoreResult.Success(Unit), store.delete(trace, SecretName.LLM_API_KEY))
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
    }

    @Test
    fun failureIsATypedResultOnEveryCall() = runTest {
        store.failure = SecretStoreError.STORAGE_FAILED
        val failed = SecretStoreResult.Failure(SecretStoreError.STORAGE_FAILED)
        assertEquals(failed, store.put(trace, SecretName.LLM_API_KEY, key))
        assertEquals(failed, store.get(trace, SecretName.LLM_API_KEY))
        assertEquals(failed, store.delete(trace, SecretName.LLM_API_KEY))
    }
}
