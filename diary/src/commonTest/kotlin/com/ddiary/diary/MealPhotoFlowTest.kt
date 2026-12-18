package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class MealPhotoFlowTest {
    private val clock = FakeClock(epochMs = 1_700_000_000_000L)
    private val logger = FakeLogger()
    private val repository = FakeMealRepository()
    private val store = FakeMealPhotoStore(clock)
    private val service = MealEntryService(repository, clock, SequentialIdGenerator(), logger)
    private val traceId = TraceId("trace-1")
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
    private val oats = MealComponent(
        name = "Oats",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbsGrams = 30.0, proteinGrams = 5.0, fatGrams = 3.0),
    )

    private fun input(photos: List<PhotoRef>?) = MealEntryInput(
        text = "Oats",
        eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
        components = listOf(oats),
        photos = photos,
    )

    private fun undo() = UndoSaveUseCase(
        DeleteRecordUseCase(FakeGlucoseRepository(), FakeInsulinRepository(), repository, clock, logger),
        FakeGlucoseRepository(), FakeInsulinRepository(), repository, clock, logger,
    )

    private suspend fun savePhoto(): PhotoRef =
        (store.save(jpeg, traceId) as PhotoStoreResult.Success).value

    @Test
    fun savedPhotoReadsBackAndIsListed() = runTest {
        val ref = savePhoto()

        assertContentEquals(jpeg, (store.read(ref, traceId) as PhotoStoreResult.Success).value)
        assertEquals(listOf(ref), (store.listRefs(traceId) as PhotoStoreResult.Success).value.map { it.ref })
    }

    @Test
    fun theStoreRejectsAnOversizedInputAndANonJpeg() = runTest {
        val oversized = jpeg + ByteArray(MealPhotoStore.MAX_BYTES)

        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE), store.save(oversized, traceId))
        assertEquals(PhotoStoreResult.Failure(PhotoStoreError.INVALID_IMAGE), store.save(byteArrayOf(1, 2, 3), traceId))
        assertTrue((store.listRefs(traceId) as PhotoStoreResult.Success).value.isEmpty())
    }

    private fun refs(vararg photos: PhotoRef) = photos.map { it.value }

    @Test
    fun logStoresNoPhotosOneAndThreeInOrder() = runTest {
        val a = savePhoto()
        val b = savePhoto()
        val c = savePhoto()

        assertEquals(emptyList(), service.log(input(null), traceId).photoRefs)
        assertEquals(emptyList(), service.log(input(emptyList()), traceId).photoRefs)
        assertEquals(refs(a), service.log(input(listOf(a)), traceId).photoRefs)
        val three = service.log(input(listOf(c, a, b)), traceId)
        assertEquals(refs(c, a, b), three.photoRefs)
        assertEquals(refs(c, a, b), repository.findActiveById(three.id)?.photoRefs)
    }

    @Test
    fun fourPhotosOrADuplicateAreRejected() = runTest {
        val a = savePhoto()
        val b = savePhoto()
        val c = savePhoto()
        val d = savePhoto()

        assertFailsWith<IllegalArgumentException> { input(listOf(a, b, c, d)) }
        assertFailsWith<IllegalArgumentException> { input(listOf(a, a)) }
    }

    @Test
    fun editKeepsReplacesAndClearsThePhotoList() = runTest {
        val a = savePhoto()
        val b = savePhoto()
        val c = savePhoto()
        val saved = service.log(input(listOf(a, b)), traceId)

        assertEquals(refs(a, b), service.edit(saved.id, input(null), traceId).photoRefs)
        assertEquals(refs(c, a), service.edit(saved.id, input(listOf(c, a)), traceId).photoRefs)
        assertEquals(refs(c, a), repository.findActiveById(saved.id)?.photoRefs)
        assertEquals(emptyList(), service.edit(saved.id, input(emptyList()), traceId).photoRefs)
        assertEquals(emptyList(), repository.findActiveById(saved.id)?.photoRefs)
    }

    @Test
    fun deleteKeepsTheFilesAndRestoreGivesTheListBack() = runTest {
        val a = savePhoto()
        val b = savePhoto()
        val saved = service.log(input(listOf(a, b)), traceId)
        val delete = DeleteRecordUseCase(
            FakeGlucoseRepository(), FakeInsulinRepository(), repository, clock, logger,
        )

        delete(RecordType.MEAL, saved.id, traceId)

        assertNull(repository.findActiveById(saved.id))
        assertContentEquals(jpeg, (store.read(a, traceId) as PhotoStoreResult.Success).value)
        assertContentEquals(jpeg, (store.read(b, traceId) as PhotoStoreResult.Success).value)
        repository.restore(saved.id)
        assertEquals(refs(a, b), repository.findActiveById(saved.id)?.photoRefs)
    }

    @Test
    fun undoOfAnEditThatClearedTheListWritesItBack() = runTest {
        val a = savePhoto()
        val b = savePhoto()
        val saved = service.log(input(listOf(a, b)), traceId)
        service.edit(saved.id, input(emptyList()), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(refs(a, b), repository.findActiveById(saved.id)?.photoRefs)
    }

    @Test
    fun undoOfAnEditThatReplacedTheListWritesTheOldOneBack() = runTest {
        val a = savePhoto()
        val saved = service.log(input(listOf(a)), traceId)
        service.edit(saved.id, input(listOf(savePhoto(), savePhoto())), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(refs(a), repository.findActiveById(saved.id)?.photoRefs)
    }

    @Test
    fun undoOfAnEditThatAddedPhotosRestoresNone() = runTest {
        val saved = service.log(input(null), traceId)
        service.edit(saved.id, input(listOf(savePhoto())), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(emptyList(), repository.findActiveById(saved.id)?.photoRefs)
    }

    @Test
    fun undoOfAnEditWithoutAPhotoChangeKeepsTheList() = runTest {
        val a = savePhoto()
        val saved = service.log(input(listOf(a)), traceId)
        service.edit(saved.id, input(null), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(refs(a), repository.findActiveById(saved.id)?.photoRefs)
    }
}
