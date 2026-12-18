package com.ddiary.ui.screen.composer

import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreError
import com.ddiary.diary.PhotoStoreResult
import com.ddiary.diary.StoredPhoto
import com.ddiary.ui.photo.MealPhotoCapture
import com.ddiary.ui.photo.MealPhotoSupport
import com.ddiary.ui.photo.MealPhotoThumbnailSource
import com.ddiary.ui.photo.PhotoCaptureResult
import com.ddiary.ui.photo.PhotoSource
import kotlinx.coroutines.CompletableDeferred

private val JPEG_BYTES = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1)

internal fun photoRef(n: Int): PhotoRef =
    checkNotNull(PhotoRef.fromUuid("00000000-0000-4000-8000-" + n.toString().padStart(12, '0')))

internal class FakeMealPhotoStore : MealPhotoStore {
    val files = linkedMapOf<PhotoRef, ByteArray>()
    val deleted = mutableListOf<PhotoRef>()
    var failure: PhotoStoreError? = null
    var saveThrows: Throwable? = null
    private var counter = 100

    override suspend fun save(bytes: ByteArray, traceId: TraceId): PhotoStoreResult<PhotoRef> {
        saveThrows?.let { throw it }
        failure?.let { return PhotoStoreResult.Failure(it) }
        val ref = photoRef(counter++)
        files[ref] = bytes
        return PhotoStoreResult.Success(ref)
    }

    override suspend fun read(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<ByteArray?> {
        failure?.let { return PhotoStoreResult.Failure(it) }
        return PhotoStoreResult.Success(files[ref])
    }

    override suspend fun delete(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<Unit> {
        files.remove(ref)
        deleted += ref
        return PhotoStoreResult.Success(Unit)
    }

    override suspend fun listRefs(traceId: TraceId): PhotoStoreResult<List<StoredPhoto>> =
        PhotoStoreResult.Success(emptyList())
}

internal class FakeMealPhotoCapture : MealPhotoCapture {
    val captured = mutableListOf<PhotoSource>()
    val discarded = mutableListOf<PhotoSource>()
    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null
    var result: PhotoCaptureResult = PhotoCaptureResult.Ready(JPEG_BYTES)

    override suspend fun capture(source: PhotoSource): PhotoCaptureResult {
        captured += source
        gate?.await()
        failure?.let { throw it }
        return result
    }

    override suspend fun discard(source: PhotoSource) {
        discarded += source
    }
}

internal fun MealControllerHarness.withPhotos(
    store: FakeMealPhotoStore,
    capture: FakeMealPhotoCapture,
    ai: MealAiSupport? = null,
): MealControllerHarness = MealControllerHarness(
    controller = MealFormController(
        this.store,
        controller.environment.copy(
            ai = ai,
            photos = MealPhotoSupport(store, capture, MealPhotoThumbnailSource { null }),
        ),
    ),
    store = this.store,
    mealRepository = mealRepository,
    logger = logger,
    clock = clock,
    favouriteRepository = favouriteRepository,
)
