package com.ddiary.platform.keystore

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.ProviderException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlobSecretStoreTest {
    private val dir = Files.createTempDirectory("secrets").toFile()
    private val cipher = FakeCipher()
    private val logger = FakeLogger()
    private val trace = TraceId("trace-1")
    private val store = BlobSecretStore(dir, cipher, SecretStoreLog(logger, FakeClock()), UnconfinedTestDispatcher())
    private val key = ApiKey("sk-secret-value-123")
    private val blobFile get() = File(dir, "llm_api_key.blob")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun putThenGetRoundTrips() = runTest {
        assertEquals(SecretStoreResult.Success(Unit), store.put(trace, SecretName.LLM_API_KEY, key))
        assertEquals(SecretStoreResult.Success<ApiKey?>(key), store.get(trace, SecretName.LLM_API_KEY))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun blobHasVersionIvAndNoPlaintext() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        val bytes = blobFile.readBytes()
        assertEquals(1, bytes[0].toInt())
        assertEquals(3, bytes[1].toInt())
        assertContentEquals(byteArrayOf(1, 2, 3), bytes.copyOfRange(2, 5))
        assertFalse(String(bytes, Charsets.ISO_8859_1).contains(key.value))
        assertFalse(File(dir, "llm_api_key.blob.tmp").exists())
    }

    @Test
    fun putOverwritesAnExistingBlobWithoutLeavingTempFile() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        val newer = ApiKey("sk-newer-value-456")
        store.put(trace, SecretName.LLM_API_KEY, newer)
        assertEquals(SecretStoreResult.Success<ApiKey?>(newer), store.get(trace, SecretName.LLM_API_KEY))
        assertEquals(listOf("llm_api_key.blob"), dir.list()!!.toList())
    }

    @Test
    fun missingFileReadsAsNull() = runTest {
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun deleteRemovesBlobAndIsIdempotent() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        assertEquals(SecretStoreResult.Success(Unit), store.delete(trace, SecretName.LLM_API_KEY))
        assertFalse(blobFile.exists())
        assertEquals(SecretStoreResult.Success(Unit), store.delete(trace, SecretName.LLM_API_KEY))
    }

    @Test
    fun undecryptableBlobIsDeletedLoggedOnceAndReadsAsNull() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        cipher.broken = true
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
        assertFalse(blobFile.exists())
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
        val record = logger.records.single()
        assertEquals("keystore.secret_unreadable", record.eventCode.value)
        assertEquals(Severity.WARN, record.severity)
        assertNull(record.error)
    }

    @Test
    fun providerExceptionOnDecryptIsTreatedAsUnreadable() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        cipher.decryptFailure = ProviderException("key invalidated")
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
        assertFalse(blobFile.exists())
        val record = logger.records.single()
        assertEquals("keystore.secret_unreadable", record.eventCode.value)
        assertEquals(trace, record.traceId)
    }

    @Test
    fun corruptBlobIsTreatedAsUnreadable() = runTest {
        blobFile.writeBytes(byteArrayOf(9, 9, 9))
        assertEquals(SecretStoreResult.Success(null), store.get(trace, SecretName.LLM_API_KEY))
        assertFalse(blobFile.exists())
        assertEquals("keystore.secret_unreadable", logger.records.single().eventCode.value)
    }

    @Test
    fun storageFailureIsTypedAndLoggedOnce() = runTest {
        cipher.failure = IOException("disk full for $key")
        assertEquals(
            SecretStoreResult.Failure(SecretStoreError.STORAGE_FAILED),
            store.put(trace, SecretName.LLM_API_KEY, key),
        )
        val record = logger.records.single()
        assertEquals("keystore.storage_failed", record.eventCode.value)
        assertEquals(trace, record.traceId)
    }

    @Test
    fun unexpectedFailureIsTypedAndLoggedOnce() = runTest {
        cipher.failure = IllegalStateException("boom")
        assertEquals(
            SecretStoreResult.Failure(SecretStoreError.UNEXPECTED),
            store.put(trace, SecretName.LLM_API_KEY, key),
        )
        assertEquals("keystore.unexpected_failure", logger.records.single().eventCode.value)
    }

    @Test
    fun cancellationIsRethrownAndNotLogged() = runTest {
        cipher.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { store.put(trace, SecretName.LLM_API_KEY, key) }
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun fatalErrorPropagatesUnwrappedAndIsNotLogged() = runTest {
        cipher.failure = OutOfMemoryError("fatal")
        assertFailsWith<OutOfMemoryError> { store.put(trace, SecretName.LLM_API_KEY, key) }
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun logRecordsNeverContainTheSecretValue() = runTest {
        store.put(trace, SecretName.LLM_API_KEY, key)
        cipher.broken = true
        store.get(trace, SecretName.LLM_API_KEY)
        cipher.failure = IOException("write failed for ${key.value}")
        cipher.broken = false
        store.put(trace, SecretName.LLM_API_KEY, key)
        assertTrue(logger.records.size >= 2)
        logger.records.forEach { assertFalse(it.toString().contains(key.value), it.eventCode.value) }
    }
}
