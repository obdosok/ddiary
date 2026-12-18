package com.ddiary.platform.keystore

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import com.ddiary.common.TraceId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlin.coroutines.cancellation.CancellationException

/** One encrypted blob file per [SecretName]; an undecryptable blob reads as "no key" (T06.2). */
internal class BlobSecretStore(
    private val directory: File,
    private val cipher: SecretCipher,
    private val log: SecretStoreLog,
    private val ioDispatcher: CoroutineDispatcher,
) : SecureSecretStore {
    private val lock = Any()

    override suspend fun put(traceId: TraceId, name: SecretName, value: ApiKey): SecretStoreResult<Unit> =
        guarded(traceId) { synchronized(lock) { write(name, value) } }

    override suspend fun get(traceId: TraceId, name: SecretName): SecretStoreResult<ApiKey?> =
        guarded(traceId) { synchronized(lock) { read(traceId, name) } }

    override suspend fun delete(traceId: TraceId, name: SecretName): SecretStoreResult<Unit> =
        guarded(traceId) { synchronized(lock) { Files.deleteIfExists(fileFor(name).toPath()) }.let { } }

    private fun write(name: SecretName, value: ApiKey) {
        val blob = SecretBlob.encode(cipher.encrypt(value.value.toByteArray(Charsets.UTF_8), aad(name)))
        directory.mkdirs()
        val target = fileFor(name)
        val temp = File(directory, "${target.name}.tmp")
        temp.writeBytes(blob)
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun read(traceId: TraceId, name: SecretName): ApiKey? {
        val file = fileFor(name)
        val plain = if (file.exists()) decryptOrNull(name, file.readBytes()) else return null
        if (plain == null) {
            log.unreadable(traceId)
            Files.deleteIfExists(file.toPath())
        }
        return plain?.let { ApiKey(String(it, Charsets.UTF_8)) }
    }

    private fun decryptOrNull(name: SecretName, blob: ByteArray): ByteArray? =
        SecretBlob.decode(blob)?.let {
            try {
                cipher.decrypt(it, aad(name))
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: ProviderException) {
                null
            }
        }

    private suspend fun <T> guarded(traceId: TraceId, block: () -> T): SecretStoreResult<T> =
        runCatching { withContext(ioDispatcher) { block() } }.fold(
            onSuccess = { SecretStoreResult.Success(it) },
            onFailure = { error ->
                when (error) {
                    is CancellationException, is Error -> throw error
                    is IOException, is GeneralSecurityException ->
                        log.failure(traceId, SecretStoreError.STORAGE_FAILED, error)
                    else -> log.failure(traceId, SecretStoreError.UNEXPECTED, error)
                }
            },
        )

    private fun fileFor(name: SecretName) = File(directory, "${name.name.lowercase()}.blob")
}

private fun aad(name: SecretName) = name.name.toByteArray(Charsets.UTF_8)
