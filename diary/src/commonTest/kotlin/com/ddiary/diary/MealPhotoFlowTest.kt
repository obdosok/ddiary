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

    private fun input(photo: PhotoRef?, removePhoto: Boolean = false) = MealEntryInput(
        text = "Oats",
        eventTime = EventTime(utcEpochMs = clock.epochMs - 60_000, utcOffsetSeconds = 0),
        components = listOf(oats),
        photoRef = photo,
        removePhoto = removePhoto,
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

    @Test
    fun logStoresThePhotoRefOnTheMealRow() = runTest {
        val ref = savePhoto()

        val saved = service.log(input(ref), traceId)

        assertEquals(ref.value, saved.photoFileRef)
        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun editSetsReplacesAndRemovesThePhotoRef() = runTest {
        val first = savePhoto()
        val second = savePhoto()
        val saved = service.log(input(null), traceId)

        assertEquals(first.value, service.edit(saved.id, input(first), traceId).photoFileRef)
        assertEquals(second.value, service.edit(saved.id, input(second), traceId).photoFileRef)
        assertEquals(second.value, service.edit(saved.id, input(null), traceId).photoFileRef)
        assertNull(service.edit(saved.id, input(null, removePhoto = true), traceId).photoFileRef)
        assertNull(repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun editWithoutAPhotoKeepsTheStoredOne() = runTest {
        val ref = savePhoto()
        val saved = service.log(input(ref), traceId)

        val edited = service.edit(saved.id, input(null), traceId)

        assertEquals(ref.value, edited.photoFileRef)
        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun removePhotoWithAPhotoRefIsRejected() = runTest {
        val ref = savePhoto()

        assertFailsWith<IllegalArgumentException> { input(ref, removePhoto = true) }
    }

    @Test
    fun logIgnoresRemovePhoto() = runTest {
        val saved = service.log(input(null, removePhoto = true), traceId)

        assertNull(saved.photoFileRef)
    }

    @Test
    fun deleteKeepsTheFileAndRestoreShowsThePhotoAgain() = runTest {
        val ref = savePhoto()
        val saved = service.log(input(ref), traceId)
        val delete = DeleteRecordUseCase(
            FakeGlucoseRepository(), FakeInsulinRepository(), repository, clock, logger,
        )

        delete(RecordType.MEAL, saved.id, traceId)

        assertNull(repository.findActiveById(saved.id))
        assertContentEquals(jpeg, (store.read(ref, traceId) as PhotoStoreResult.Success).value)
        repository.restore(saved.id)
        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun undoOfAnEditThatRemovedThePhotoWritesItBack() = runTest {
        val ref = savePhoto()
        val saved = service.log(input(ref), traceId)
        service.edit(saved.id, input(null, removePhoto = true), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun undoOfAnEditThatReplacedThePhotoWritesTheOldOneBack() = runTest {
        val ref = savePhoto()
        val saved = service.log(input(ref), traceId)
        service.edit(saved.id, input(savePhoto()), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun undoOfAnEditThatAddedAPhotoRestoresNone() = runTest {
        val saved = service.log(input(null), traceId)
        service.edit(saved.id, input(savePhoto()), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertNull(repository.findActiveById(saved.id)?.photoFileRef)
    }

    @Test
    fun undoOfAnEditWithoutAPhotoChangeKeepsThePhoto() = runTest {
        val ref = savePhoto()
        val saved = service.log(input(ref), traceId)
        service.edit(saved.id, input(null), traceId)

        assertEquals(RecordActionResult.Done, undo().undoEdit(saved, traceId))

        assertEquals(ref.value, repository.findActiveById(saved.id)?.photoFileRef)
    }
}
