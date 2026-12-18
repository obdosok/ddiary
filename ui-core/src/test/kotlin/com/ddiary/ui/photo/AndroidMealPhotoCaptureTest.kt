package com.ddiary.ui.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import com.ddiary.diary.MealPhotoStore
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.cancellation.CancellationException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** T04.33 capture step: long edge, byte limit, no EXIF after re-encode, error state and temp file deletion. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidMealPhotoCaptureTest {
    private companion object {
        const val CHANNELS = 256
    }

    private class FakeReader(
        private val bytes: ByteArray?,
        private val readFailure: Throwable? = null,
        private val discardFailure: Throwable? = null,
    ) : PhotoSourceReader {
        val discarded = mutableListOf<PhotoSource>()

        override fun read(source: PhotoSource, maxBytes: Int): ByteArray? {
            readFailure?.let { throw it }
            return bytes
        }

        override fun discard(source: PhotoSource) {
            if (source.temporary) discarded += source
            discardFailure?.let { throw it }
        }
    }

    private val logger = FakeLogger()

    private fun captureOf(reader: PhotoSourceReader, maxBytes: Int = MealPhotoStore.MAX_BYTES) =
        AndroidMealPhotoCapture(reader, logger, FakeIdGenerator(), FakeClock(1L), Dispatchers.Unconfined, maxBytes)

    private val temporary = PhotoSource("content://cache/capture.jpg", temporary = true)

    private fun noisy(width: Int, height: Int): ByteArray {
        val random = Random(1)
        val pixels = IntArray(width * height) {
            Color.rgb(random.nextInt(CHANNELS), random.nextInt(CHANNELS), random.nextInt(CHANNELS))
        }
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        return out.toByteArray()
    }

    private fun withExif(jpeg: ByteArray, orientation: Int = ExifInterface.ORIENTATION_NORMAL): ByteArray {
        val file = File.createTempFile("source", ".jpg")
        try {
            file.writeBytes(jpeg)
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_MAKE, "ACME")
                setAttribute(ExifInterface.TAG_MODEL, "Phone 9")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,13/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
            return file.readBytes()
        } finally {
            file.delete()
        }
    }

    private fun capture(
        bytes: ByteArray?,
        maxBytes: Int = MealPhotoStore.MAX_BYTES,
    ): Pair<PhotoCaptureResult, FakeReader> {
        val reader = FakeReader(bytes)
        val result = runBlocking { captureOf(reader, maxBytes).capture(temporary) }
        return result to reader
    }

    private fun size(jpeg: ByteArray): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
        return options.outWidth to options.outHeight
    }

    @Test
    fun aLargeImageIsScaledToTheLongEdgeLimit() {
        val (result, _) = capture(noisy(3200, 2400))

        val (width, height) = size(assertIs<PhotoCaptureResult.Ready>(result).jpeg)
        assertEquals(MealPhotoCapture.MAX_LONG_EDGE, max(width, height))
        assertEquals(1176, height)
    }

    @Test
    fun aSmallImageKeepsItsSize() {
        val (result, _) = capture(noisy(800, 600))

        assertEquals(800 to 600, size(assertIs<PhotoCaptureResult.Ready>(result).jpeg))
    }

    @Test
    fun theQualityDropsUntilTheResultFitsTheByteLimit() {
        val source = noisy(1600, 1200)
        val roomy = assertIs<PhotoCaptureResult.Ready>(capture(source).first).jpeg
        val limit = roomy.size / 2

        val tight = assertIs<PhotoCaptureResult.Ready>(capture(source, maxBytes = limit).first).jpeg

        assertTrue(tight.size <= limit, "${tight.size} > $limit")
        assertTrue(tight.size < roomy.size)
        assertEquals(0xFF.toByte(), tight[0])
        assertEquals(0xD8.toByte(), tight[1])
    }

    @Test
    fun anImageThatCannotFitEvenAtTheLowestQualityIsUnreadable() {
        assertIs<PhotoCaptureResult.Unreadable>(capture(noisy(800, 600), maxBytes = 200).first)
    }

    @Test
    fun exifIsAbsentAfterReEncoding() {
        val source = withExif(noisy(800, 600))
        val before = ExifInterface(ByteArrayInputStream(source))
        assertEquals("ACME", before.getAttribute(ExifInterface.TAG_MAKE))
        assertTrue(before.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null)

        val jpeg = assertIs<PhotoCaptureResult.Ready>(capture(source).first).jpeg

        val after = ExifInterface(ByteArrayInputStream(jpeg))
        assertNull(after.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(after.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(after.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue(String(jpeg, Charsets.ISO_8859_1).indexOf("Exif") < 0)
    }

    @Test
    fun theExifRotationIsAppliedBeforeItIsDropped() {
        val source = withExif(noisy(800, 600), ExifInterface.ORIENTATION_ROTATE_90)

        val jpeg = assertIs<PhotoCaptureResult.Ready>(capture(source).first).jpeg

        assertEquals(600 to 800, size(jpeg))
        assertEquals(
            ExifInterface.ORIENTATION_UNDEFINED,
            ExifInterface(ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0),
        )
    }

    @Test
    fun bytesThatAreNotAnImageGiveTheErrorStateAndTheTempFileIsStillDeleted() {
        val (result, reader) = capture(ByteArray(64) { it.toByte() })

        assertIs<PhotoCaptureResult.Unreadable>(result)
        assertEquals(listOf(temporary), reader.discarded)
    }

    @Test
    fun aMissingSourceGivesTheErrorState() {
        val (result, reader) = capture(null)

        assertIs<PhotoCaptureResult.Unreadable>(result)
        assertEquals(listOf(temporary), reader.discarded)
    }

    @Test
    fun theTempFileIsDeletedAfterASuccessfulRead() {
        val (result, reader) = capture(noisy(400, 300))

        assertIs<PhotoCaptureResult.Ready>(result)
        assertEquals(listOf(temporary), reader.discarded)
    }

    @Test
    fun aPickedImageIsNeverDeleted() {
        val reader = FakeReader(noisy(400, 300))

        runBlocking {
            captureOf(reader).capture(PhotoSource("content://picker/1", false))
        }

        assertTrue(reader.discarded.isEmpty())
    }

    @Test
    fun aReaderThatThrowsGivesTheErrorStateAndTheTempFileIsDeleted() {
        val reader = FakeReader(null, readFailure = java.io.IOException("gone"))

        val result = runBlocking { captureOf(reader).capture(temporary) }

        assertIs<PhotoCaptureResult.Unreadable>(result)
        assertEquals(listOf(temporary), reader.discarded)
    }

    @Test
    fun cancellationIsRethrownAndTheTempFileIsStillDeleted() {
        val reader = FakeReader(null, readFailure = CancellationException("cancelled"))

        assertFailsWith<CancellationException> { runBlocking { captureOf(reader).capture(temporary) } }

        assertEquals(listOf(temporary), reader.discarded)
    }

    @Test
    fun aFailingDeleteKeepsTheReadyResultAndIsLoggedOnce() {
        val reader = FakeReader(noisy(400, 300), discardFailure = java.io.IOException("locked"))

        val result = runBlocking { captureOf(reader).capture(temporary) }

        assertIs<PhotoCaptureResult.Ready>(result)
        assertEquals(listOf("ui.photo_discard_failed"), logger.records.map { it.eventCode.value })
        assertTrue(logger.records.single().error.toString().indexOf("capture.jpg") < 0)
    }

    @Test
    fun aFailingDeleteKeepsTheRealFailureAndIsLoggedOnce() {
        val reader = FakeReader(ByteArray(64), discardFailure = java.io.IOException("locked"))

        val result = runBlocking { captureOf(reader).capture(temporary) }

        assertIs<PhotoCaptureResult.Unreadable>(result)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun aFailingDeleteDoesNotHideCancellation() {
        val reader = FakeReader(
            null,
            readFailure = CancellationException("cancelled"),
            discardFailure = java.io.IOException("locked"),
        )

        assertFailsWith<CancellationException> { runBlocking { captureOf(reader).capture(temporary) } }

        assertEquals(1, logger.records.size)
    }

    @Test
    fun aLargeSourceIsSampledDownWithinTheEdgeAndByteLimits() {
        val bitmap = Bitmap.createBitmap(6000, 4000, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(200, 120, 40))
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        bitmap.recycle()

        val (result, _) = capture(out.toByteArray())

        val jpeg = assertIs<PhotoCaptureResult.Ready>(result).jpeg
        val (width, height) = size(jpeg)
        assertEquals(MealPhotoCapture.MAX_LONG_EDGE, max(width, height))
        assertEquals(1045, height)
        assertTrue(jpeg.size <= MealPhotoStore.MAX_BYTES)
    }
}
