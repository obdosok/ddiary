package com.ddiary.data

import com.ddiary.common.Severity
import com.ddiary.common.TraceId
import com.ddiary.diary.MealPhotoStore
import com.ddiary.diary.PhotoRef
import com.ddiary.diary.PhotoStoreError
import com.ddiary.diary.PhotoStoreResult
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class FileMealPhotoStoreTest {
    private val clock = PhotoTestClock(1_700_000_000_000L)
    private val files = MemoryPhotoFiles(clock)
    private val logger = PhotoTestLogger()
    private val traceId = TraceId("trace-1")
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 9, 8, 7)

    private fun store(ids: com.ddiary.common.IdGenerator = PhotoTestIds()) =
        FileMealPhotoStore(files, ids, clock, logger, UnconfinedTestDispatcher())

    @Test
    fun savesUnderAFreshUuidJpegNameAndReadsBack() = runTest {
        val store = store()

        val ref = (store.save(jpeg, traceId) as PhotoStoreResult.Success).value

        assertEquals("00000000-0000-4000-8000-000000000001.jpg", ref.value)
        assertContentEquals(jpeg, (store.read(ref, traceId) as PhotoStoreResult.Success).value)
        assertEquals(listOf(ref.value), files.files.keys.toList())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun readOfAMissingFileIsNullAndDeleteIsIdempotent() = runTest {
        val store = store()
        val ref = checkNotNull(PhotoRef.fromUuid("00000000-0000-4000-8000-0000000000aa"))

        assertEquals(PhotoStoreResult.Success(null), store.read(ref, traceId))
        assertEquals(PhotoStoreResult.Success(Unit), store.delete(ref, traceId))
    }

    @Test
    fun deleteRemovesTheFile() = runTest {
        val store = store()
        val ref = (store.save(jpeg, traceId) as PhotoStoreResult.Success).value

        store.delete(ref, traceId)

        assertNull((store.read(ref, traceId) as PhotoStoreResult.Success).value)
    }

    @Test
    fun rejectsOversizedAndNonJpegInputWithoutWritingOrLogging() = runTest {
        val store = store()
        val oversized = jpeg + ByteArray(MealPhotoStore.MAX_BYTES)
        val atLimit = jpeg + ByteArray(MealPhotoStore.MAX_BYTES - jpeg.size)

        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE), store.save(oversized, traceId))
        val notJpeg = byteArrayOf(1, 2, 3, 4)
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE), store.save(notJpeg, traceId))
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE), store.save(ByteArray(0), traceId))
        assertTrue(files.files.isEmpty())
        assertTrue(logger.records.isEmpty())
        assertTrue(store.save(atLimit, traceId) is PhotoStoreResult.Success)
    }

    @Test
    fun listsOnlyFilesWithAValidRefName() = runTest {
        val store = store()
        val ref = (store.save(jpeg, traceId) as PhotoStoreResult.Success).value
        files.files["notes.txt"] = ByteArray(1) to 0L
        files.files["../escape.jpg"] = ByteArray(1) to 0L

        val listed = (store.listRefs(traceId) as PhotoStoreResult.Success).value

        assertEquals(listOf(ref), listed.map { it.ref })
        assertEquals(clock.epochMs, listed.single().modifiedAtMs)
    }

    @Test
    fun storageFailureIsLoggedOnceWithTheTraceIdAndNoPath() = runTest {
        val store = store()
        files.failure = PhotoStorageException(java.io.IOException("/data/secret/path.jpg"))
        val ref = checkNotNull(PhotoRef.fromUuid("00000000-0000-4000-8000-0000000000aa"))

        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.STORAGE_FAILED), store.save(jpeg, traceId))
        assertEquals(1, logger.records.size)
        assertEquals(traceId, logger.records.single().traceId)
        assertEquals("data.photo_storage_failed", logger.records.single().eventCode.value)
        assertEquals(Severity.ERROR, logger.records.single().severity)
        val logged = logger.records.single().error.toString()
        assertFalse(logged.contains("/data/secret"), logged)
        assertFalse(logged.contains("path.jpg"), logged)
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.STORAGE_FAILED), store.read(ref, traceId))
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.STORAGE_FAILED), store.delete(ref, traceId))
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.STORAGE_FAILED), store.listRefs(traceId))
        assertEquals(4, logger.records.size)
    }

    @Test
    fun unexpectedFailureIsLoggedOnce() = runTest {
        val store = store()
        files.failure = IllegalStateException("boom")

        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.UNEXPECTED), store.save(jpeg, traceId))

        assertEquals(1, logger.records.size)
        assertEquals("data.photo_unexpected_failure", logger.records.single().eventCode.value)
    }

    @Test
    fun anIdThatIsNotAUuidIsAnUnexpectedFailure() = runTest {
        val store = store(object : com.ddiary.common.IdGenerator {
            override fun nextId(): String = "../x"
        })

        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.UNEXPECTED), store.save(jpeg, traceId))
        assertTrue(files.files.isEmpty())
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationAndErrorsAreRethrownWithoutLogging() = runTest {
        val store = store()
        files.failure = CancellationException("cancelled")
        assertFailsWith<CancellationException> { store.save(jpeg, traceId) }
        files.failure = OutOfMemoryError()
        assertFailsWith<OutOfMemoryError> { store.save(jpeg, traceId) }
        assertTrue(logger.records.isEmpty())
    }
}
