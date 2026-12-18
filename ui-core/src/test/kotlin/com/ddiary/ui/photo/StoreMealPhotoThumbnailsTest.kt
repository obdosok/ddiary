package com.ddiary.ui.photo

import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreResult
import com.ddiary.diary.StoredPhoto
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import kotlin.test.Test
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreMealPhotoThumbnailsTest {
    private val ref = checkNotNull(PhotoRef.fromUuid("11111111-1111-4111-8111-111111111111"))

    private class FakeStore(private val bytes: ByteArray?) : MealPhotoStore {
        override suspend fun save(bytes: ByteArray, traceId: TraceId): PhotoStoreResult<PhotoRef> = error("unused")

        override suspend fun read(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<ByteArray?> =
            PhotoStoreResult.Success(bytes)

        override suspend fun delete(ref: PhotoRef, traceId: TraceId): PhotoStoreResult<Unit> = error("unused")

        override suspend fun listRefs(traceId: TraceId): PhotoStoreResult<List<StoredPhoto>> = error("unused")
    }

    private fun thumbnail(bytes: ByteArray?) = runBlocking {
        StoreMealPhotoThumbnails(FakeStore(bytes), FakeIdGenerator(), Dispatchers.Unconfined).thumbnail(ref)
    }

    @Test
    fun bytesThatAreNotAnImageShowNoThumbnail() {
        assertNull(thumbnail(ByteArray(64) { it.toByte() }))
    }

    @Test
    fun aMissingFileShowsNoThumbnail() {
        assertNull(thumbnail(null))
    }
}
