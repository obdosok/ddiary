package com.ddiary.data

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreError
import com.ddiary.diary.PhotoStoreResult
import com.ddiary.diary.StoredPhoto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * [MealPhotoStore] over private [PhotoFiles] (architecture 4.6; docs/specs/0003-core-data.md): accepts
 * only a JPEG within [MealPhotoStore.MAX_BYTES], names files `<uuid>.jpg`, and logs one redacted record
 * per failure with the caller's `TraceId` (ADR 0008), never a file name or image data.
 */
internal class FileMealPhotoStore(
    private val files: PhotoFiles,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : MealPhotoStore {
    override suspend fun save(bytes: ByteArray, traceId: TraceId): PhotoStoreResult<PhotoRef> {
        if (!MealPhotoStore.isAcceptableJpeg(bytes)) {
            return PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE)
        }
        val outcome = withContext(ioDispatcher) {
            runCatching {
                val ref = checkNotNull(PhotoRef.fromUuid(idGenerator.nextId())) { "Id is not a lower-case UUID" }
                files.write(ref.value, bytes)
                ref
            }
        }
        return settle(traceId, outcome)
    }

    override suspend fun read(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<ByteArray?> =
        settle(traceId, withContext(ioDispatcher) { runCatching { files.read(ref.value) } })

    override suspend fun delete(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<Unit> =
        settle(traceId, withContext(ioDispatcher) { runCatching { files.delete(ref.value) } })

    override suspend fun listRefs(traceId: TraceId): PhotoStoreResult<List<StoredPhoto>> =
        settle(
            traceId,
            withContext(ioDispatcher) {
                runCatching {
                    files.list().filter { !it.isTemp }.mapNotNull { file ->
                        PhotoRef.parse(file.name)?.let { StoredPhoto(it, file.modifiedAtMs) }
                    }
                }
            },
        )

    /**
     * Deletes temp files last written at or before [cutoffMs]; returns how many were deleted. Blocking:
     * the caller runs it on the I/O dispatcher.
     */
    fun deleteStaleTempFiles(cutoffMs: Long, traceId: TraceId): PhotoStoreResult<Int> =
        settle(
            traceId,
            runCatching {
                files.list().filter { it.isTemp && it.modifiedAtMs <= cutoffMs }
                    .onEach { files.delete(it.name) }
                    .size
            },
        )

    private fun <T> settle(traceId: TraceId, outcome: Result<T>): PhotoStoreResult<T> =
        outcome.fold(
            onSuccess = { PhotoStoreResult.Success(it) },
            onFailure = { error ->
                when (error) {
                    is CancellationException, is Error -> throw error
                    is PhotoStorageException -> failure(traceId, PhotoStoreError.STORAGE_FAILED, STORAGE_FAILED, error)
                    else -> failure(traceId, PhotoStoreError.UNEXPECTED, UNEXPECTED, error)
                }
            },
        )

    private fun failure(
        traceId: TraceId,
        kind: PhotoStoreError,
        code: LogEventCode,
        error: Throwable,
    ): PhotoStoreResult.Failure {
        logger.log(
            LogRecord(
                traceId = traceId,
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.ERROR,
                eventCode = code,
                error = RedactedError.from(error),
            ),
        )
        return PhotoStoreResult.Failure(kind)
    }

    private companion object {
        val STORAGE_FAILED = LogEventCode("data.photo_storage_failed")
        val UNEXPECTED = LogEventCode("data.photo_unexpected_failure")
    }
}
