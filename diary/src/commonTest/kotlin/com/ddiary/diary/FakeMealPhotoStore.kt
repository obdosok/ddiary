package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.TraceId

/** In-memory [MealPhotoStore] applying the adapter's rules: JPEG marker, size limit, ref validation. */
internal class FakeMealPhotoStore(private val clock: Clock) : MealPhotoStore {
    private val files = linkedMapOf<PhotoRef, Pair<ByteArray, Long>>()
    private var counter = 0

    /** Set to make every call fail with this error, like a broken disk. */
    var failure: PhotoStoreError? = null

    override suspend fun save(bytes: ByteArray, traceId: TraceId): PhotoStoreResult<PhotoRef> {
        val rejection = failure ?: PhotoStoreError.INVALID_IMAGE.takeUnless { MealPhotoStore.isAcceptableJpeg(bytes) }
        if (rejection != null) return PhotoStoreResult.Failure(rejection)
        counter++
        val ref = checkNotNull(PhotoRef.fromUuid("00000000-0000-4000-8000-" + counter.toString().padStart(12, '0')))
        files[ref] = bytes.copyOf() to clock.nowUtcEpochMs()
        return PhotoStoreResult.Success(ref)
    }

    override suspend fun read(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<ByteArray?> {
        failure?.let { return PhotoStoreResult.Failure(it) }
        return PhotoStoreResult.Success(files[ref]?.first?.copyOf())
    }

    override suspend fun delete(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<Unit> {
        failure?.let { return PhotoStoreResult.Failure(it) }
        files.remove(ref)
        return PhotoStoreResult.Success(Unit)
    }

    override suspend fun listRefs(traceId: TraceId): PhotoStoreResult<List<StoredPhoto>> {
        failure?.let { return PhotoStoreResult.Failure(it) }
        return PhotoStoreResult.Success(files.map { (ref, file) -> StoredPhoto(ref, file.second) })
    }
}
