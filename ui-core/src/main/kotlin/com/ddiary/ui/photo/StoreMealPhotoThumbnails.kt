package com.ddiary.ui.photo

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.ddiary.common.IdGenerator
import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreResult
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Decodes a small preview from the private store; the store logs its own failures (ADR 0008). */
class StoreMealPhotoThumbnails(
    private val store: MealPhotoStore,
    private val idGenerator: IdGenerator,
    private val dispatcher: CoroutineDispatcher,
) : MealPhotoThumbnailSource {
    private val cache = LruCache<String, ImageBitmap>(CACHE_SIZE)

    override suspend fun thumbnail(ref: PhotoRef): ImageBitmap? {
        cache.get(ref.value)?.let { return it }
        val bytes = (store.read(ref, TraceId(idGenerator.nextId())) as? PhotoStoreResult.Success)?.value
        return bytes?.let { withContext(dispatcher) { decode(it) } }?.also { cache.put(ref.value, it) }
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val outcome = runCatching { decodeSampled(bytes) }
        val failure = outcome.exceptionOrNull()
        if (failure is CancellationException || (failure is Error && failure !is OutOfMemoryError)) throw failure
        return outcome.getOrNull()
    }

    private fun decodeSampled(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMBNAIL_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private companion object {
        const val CACHE_SIZE = 24
        const val THUMBNAIL_EDGE = 256
    }
}
