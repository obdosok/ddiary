package com.ddiary.ui.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Decodes the image, applies its EXIF rotation, scales the long edge to at most [MealPhotoCapture.MAX_LONG_EDGE] and
 * re-encodes it as JPEG, lowering the quality until it fits [maxBytes]. Re-encoding writes no EXIF, so location and
 * device data are gone (spec 7.4, threat model); the temporary source is deleted afterwards. A failing delete is
 * logged once (event code and redacted error, never the URI) and never changes the capture outcome.
 */
class AndroidMealPhotoCapture(
    private val reader: PhotoSourceReader,
    private val logger: Logger,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher,
    private val maxBytes: Int = MealPhotoStore.MAX_BYTES,
) : MealPhotoCapture {
    override suspend fun capture(source: PhotoSource): PhotoCaptureResult = withContext(dispatcher) {
        try {
            val outcome = runCatching { encode(source) }
            val failure = outcome.exceptionOrNull()
            if (failure is CancellationException || (failure is Error && failure !is OutOfMemoryError)) throw failure
            outcome.getOrNull() ?: PhotoCaptureResult.Unreadable(failure)
        } finally {
            discardQuietly(source)
        }
    }

    override suspend fun discard(source: PhotoSource) = withContext(dispatcher) { discardQuietly(source) }

    private fun discardQuietly(source: PhotoSource) {
        val failure = runCatching { reader.discard(source) }.exceptionOrNull() ?: return
        if (failure is CancellationException) throw failure
        logger.log(
            LogRecord(
                traceId = TraceId(idGenerator.nextId()),
                utcEpochMs = clock.nowUtcEpochMs(),
                severity = Severity.WARN,
                eventCode = DISCARD_FAILED,
                error = RedactedError.from(failure),
            ),
        )
    }

    private fun encode(source: PhotoSource): PhotoCaptureResult {
        val bitmap = reader.read(source, MAX_SOURCE_BYTES)?.let(::decodeUpright)
        return if (bitmap == null) {
            PhotoCaptureResult.Unreadable()
        } else {
            try {
                compress(bitmap)
            } finally {
                bitmap.recycle()
            }
        }
    }

    /** Decoded near the target size, rotated upright and scaled to the long edge limit; `null` when not an image. */
    private fun decodeUpright(raw: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        val longEdge = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longEdge / (sample * 2) >= MealPhotoCapture.MAX_LONG_EDGE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = if (longEdge <= 0) null else BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
        val orientation = decoded?.let { orientation(raw) }
        return decoded?.let { upright(it, orientation ?: ExifInterface.ORIENTATION_NORMAL) }
    }

    private fun orientation(raw: ByteArray): Int =
        ExifInterface(ByteArrayInputStream(raw))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

    private fun upright(decoded: Bitmap, orientation: Int): Bitmap {
        val scale = min(1f, MealPhotoCapture.MAX_LONG_EDGE.toFloat() / max(decoded.width, decoded.height))
        val matrix = Matrix().apply { postScale(scale, scale) }
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(DEGREES_90)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(DEGREES_180)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(DEGREES_270)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(DEGREES_270)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(DEGREES_90)
                matrix.postScale(-1f, 1f)
            }
        }
        val result = if (matrix.isIdentity) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
        if (result !== decoded) decoded.recycle()
        return result
    }

    private fun compress(bitmap: Bitmap): PhotoCaptureResult {
        for (quality in QUALITIES) {
            val out = ByteArrayOutputStream()
            if (bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out) && out.size() <= maxBytes) {
                return PhotoCaptureResult.Ready(out.toByteArray())
            }
        }
        return PhotoCaptureResult.Unreadable()
    }

    private companion object {
        val DISCARD_FAILED = LogEventCode("ui.photo_discard_failed")

        /** A camera JPEG is a few MB; an image over this is refused instead of read into memory (see the reader). */
        const val MAX_SOURCE_BYTES = 24 * 1024 * 1024
        val QUALITIES = intArrayOf(90, 80, 70, 60, 50, 40, 30)
        const val DEGREES_90 = 90f
        const val DEGREES_180 = 180f
        const val DEGREES_270 = 270f
    }
}
