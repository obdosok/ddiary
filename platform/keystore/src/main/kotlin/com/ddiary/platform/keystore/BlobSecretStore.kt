package com.ddiary.platform.keystore

import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.SecretStoreError
import com.ddiary.common.SecretStoreResult
import com.ddiary.common.SecureSecretStore
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import kotlin.coroutines.cancellation.CancellationException

/** One encrypted blob file per [SecretName]; an undecryptable blob reads as "no key" (T06.2). */
internal class BlobSecretStore(
    private val directory: File,
    private val cipher: SecretCipher,
    private val log: SecretStoreLog,
) : SecureSecretStore {
    private val lock = Any()

    override suspend fun put(name: SecretName, value: ApiKey): SecretStoreResult<Unit> =
        guarded { synchronized(lock) { write(name, value) } }

    override suspend fun get(name: SecretName): SecretStoreResult<ApiKey?> =
        guarded { synchronized(lock) { read(name) } }

    override suspend fun delete(name: SecretName): SecretStoreResult<Unit> =
        guarded { synchronized(lock) { Files.deleteIfExists(fileFor(name).toPath()) }.let { } }

    private fun write(name: SecretName, value: ApiKey) {
        val blob = SecretBlob.encode(cipher.encrypt(value.value.toByteArray(Charsets.UTF_8), aad(name)))
        directory.mkdirs()
        val target = fileFor(name)
        val temp = File(directory, "${target.name}.tmp")
        temp.writeBytes(blob)
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private fun read(name: SecretName): ApiKey? {
        val file = fileFor(name)
        val plain = if (file.exists()) decryptOrNull(name, file.readBytes()) else return null
        if (plain == null) {
            log.unreadable()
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
            }
        }

    private fun <T> guarded(block: () -> T): SecretStoreResult<T> =
        runCatching(block).fold(
            onSuccess = { SecretStoreResult.Success(it) },
            onFailure = { error ->
                when (error) {
                    is CancellationException -> throw error
                    is IOException, is GeneralSecurityException -> log.failure(SecretStoreError.STORAGE_FAILED, error)
                    else -> log.failure(SecretStoreError.UNEXPECTED, error)
                }
            },
        )

    private fun fileFor(name: SecretName) = File(directory, "${name.name.lowercase()}.blob")
}

private fun aad(name: SecretName) = name.name.toByteArray(Charsets.UTF_8)
