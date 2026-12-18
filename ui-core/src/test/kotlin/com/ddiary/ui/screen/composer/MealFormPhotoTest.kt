package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.diary.AiAvailability
import com.ddiary.diary.PhotoStoreError
import com.ddiary.diary.RepeatComponent
import com.ddiary.diary.RepeatMealDraft
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.photo.PhotoCaptureResult
import com.ddiary.ui.photo.PhotoSource
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** T04.33: photos in the meal form, with fakes for the capture step, the private store and the AI call. */
class MealFormPhotoTest {
    private class Rig(
        val h: MealControllerHarness,
        val files: FakeMealPhotoStore,
        val capture: FakeMealPhotoCapture,
        val access: FakeAiAccess,
        val analysis: FakeMealAiAnalysis,
    )

    private fun TestScope.rig(ai: AiAvailability = AiAvailability.Ready): Rig {
        val files = FakeMealPhotoStore()
        val capture = FakeMealPhotoCapture()
        val access = FakeAiAccess(ai)
        val analysis = FakeMealAiAnalysis()
        val h = createMealHarness(this).withPhotos(files, capture, MealAiSupport(access, analysis))
        h.controller.onOpened(showFavourites = false)
        return Rig(h, files, capture, access, analysis)
    }

    private fun Rig.pick(uri: String = "content://picked") = h.controller.onPhotoPicked(PhotoSource(uri, false))

    @Test
    fun aPhotoIsStoredAppendedInOrderAndNothingIsSentWhileTextIsTyped() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")

        r.pick()
        advanceUntilIdle()
        r.pick()
        advanceUntilIdle()

        assertEquals(r.files.files.keys.toList(), r.h.meal.photos)
        assertEquals(2, r.h.meal.photos.size)
        assertFalse(r.h.meal.photoBusy)
        assertEquals("pea soup", r.h.meal.search.query)
        assertTrue(r.analysis.inputs.isEmpty())
    }

    @Test
    fun parseSendsAllPhotosAndTheTypedTextInOneRequest() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.pick()
        advanceUntilIdle()
        r.pick()
        advanceUntilIdle()

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertEquals("pea soup", input.text)
        assertEquals(2, input.photoBytes.size)
        assertContentEquals(r.files.files.values.first(), input.photoBytes.first())
    }

    @Test
    fun aPhotoWithNoTextParsesStraightAwayWhenAiIsReadyAndNamesTheMeal() = runMealFormTest {
        val r = rig()

        r.pick()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertNull(input.text)
        assertEquals(1, input.photoBytes.size)
        assertEquals("Meal", r.h.meal.description)
        assertEquals(MacroSource.LLM, r.h.meal.components.single().macroSource)
        assertEquals(1, r.h.meal.photos.size)
    }

    @Test
    fun aPhotoWithNoTextOnlyAttachesWhenAiIsNotReady() = runMealFormTest {
        for (state in listOf(AiAvailability.NotSetUp, AiAvailability.NeedsConsent("Provider", "api.example.com"))) {
            val r = rig(state)

            r.pick()
            advanceUntilIdle()

            assertTrue(r.analysis.inputs.isEmpty())
            assertNull(r.h.meal.ai.gate)
            assertEquals(1, r.h.meal.photos.size)
            assertTrue(r.h.meal.components.isEmpty())
        }
    }

    @Test
    fun aPhotoWithAnotherComponentAlreadyInTheFormIsOnlyAttached() = runMealFormTest {
        val r = rig()
        r.h.controller.onComponentAdded("Toast")

        r.pick()
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals(1, r.h.meal.photos.size)
    }

    @Test
    fun theFourthPhotoIsRefusedAndItsTemporaryFileDiscarded() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        repeat(3) {
            r.pick()
            advanceUntilIdle()
        }

        val extra = PhotoSource("content://fourth", true)
        r.h.controller.onPhotoPicked(extra)
        advanceUntilIdle()

        assertEquals(3, r.h.meal.photos.size)
        assertFalse(r.h.meal.canAddPhoto())
        assertEquals(3, r.capture.captured.size)
        assertEquals(listOf(extra), r.capture.discarded)
    }

    @Test
    fun removePhotoDropsItAndDeletesAFilePickedInThisFormOnly() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.pick()
        advanceUntilIdle()
        val added = r.h.meal.photos.single()

        r.h.controller.onPhotoRemoved(added)
        advanceUntilIdle()

        assertTrue(r.h.meal.photos.isEmpty())
        assertEquals(listOf(added), r.files.deleted)

        val saved = photoRef(7)
        r.h.store.updateMeal { it.copy(photos = listOf(saved), openingPhotos = listOf(saved)) }
        r.h.controller.onPhotoRemoved(saved)
        advanceUntilIdle()

        assertTrue(r.h.meal.photos.isEmpty())
        assertEquals(listOf(added), r.files.deleted)
    }

    @Test
    fun savingPassesThePhotosInCaptureOrder() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.h.controller.onComponentAdded("Toast")
        r.pick()
        advanceUntilIdle()
        r.pick()
        advanceUntilIdle()
        fillToast(r)

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals(r.h.meal.photos.map { it.value }, r.h.mealRepository.inserted.single().photoRefs)
    }

    @Test
    fun savingIsIgnoredWhileAPhotoIsBeingStored() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.capture.gate = CompletableDeferred()
        r.h.controller.onComponentAdded("Toast")
        fillToast(r)
        r.pick()
        advanceUntilIdle()
        assertTrue(r.h.meal.photoBusy)

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertTrue(r.h.mealRepository.inserted.isEmpty())
        r.capture.gate?.complete(Unit)
        advanceUntilIdle()
        assertFalse(r.h.meal.photoBusy)
    }

    private fun fillToast(r: Rig) {
        val key = checkNotNull(r.h.meal.expandedKey)
        r.h.controller.onUnitSelected(key, "slice")
        r.h.controller.onComponentCountChanged(key, "1")
        r.h.controller.onComponentCarbsChanged(key, "10")
        r.h.controller.onComponentProteinChanged(key, "2")
        r.h.controller.onComponentFatChanged(key, "1")
    }

    private fun Rig.openEditor(photos: List<String>) {
        val reading = storedMeal().copy(photoRefs = photos)
        h.mealRepository.seed(reading)
        val time = EventTime(reading.eventTime.utcEpochMs, utcOffsetSeconds = 0)
        h.store.update {
            it.copy(
                editingRecordId = reading.id,
                selectedTab = ComposerTab.MEAL,
                time = TimeChipState(anchor = time, opening = time, selected = time, editing = true),
                meal = h.controller.prefill(reading),
            )
        }
    }

    @Test
    fun editingKeepsReplacesOrClearsTheStoredPhotos() = runMealFormTest {
        val first = photoRef(1).value
        val second = photoRef(2).value
        val r = rig(AiAvailability.NotSetUp)
        r.openEditor(listOf(first, second))
        assertEquals(listOf(first, second), r.h.meal.photos.map { it.value })

        r.h.store.updateMeal { it.copy(portionFactor = 2.0) }
        r.h.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(listOf(first, second), r.h.mealRepository.updated.last().photoRefs)

        r.openEditor(listOf(first, second))
        r.h.controller.onPhotoRemoved(photoRef(1))
        r.h.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(listOf(second), r.h.mealRepository.updated.last().photoRefs)

        r.openEditor(listOf(first, second))
        r.h.controller.onPhotoRemoved(photoRef(1))
        r.h.controller.onPhotoRemoved(photoRef(2))
        r.h.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(emptyList(), r.h.mealRepository.updated.last().photoRefs)
    }

    @Test
    fun removingAPhotoMakesTheEditorDirtyAndAnUntouchedEditorIsNot() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.openEditor(listOf(photoRef(1).value))
        assertFalse(r.h.meal.differsFromOpening())

        r.h.controller.onPhotoRemoved(photoRef(1))

        assertTrue(r.h.meal.differsFromOpening())
    }

    @Test
    fun repeatCopiesNoPhotos() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.h.store.updateMeal { it.copy(photos = listOf(photoRef(1)), openingPhotos = listOf(photoRef(1))) }
        val draft = RepeatMealDraft(
            text = "Toast",
            eventTime = r.h.store.current().time.selected,
            components = listOf(
                RepeatComponent("Toast", NaturalUnit.G, 100.0, 10.0, 2.0, 1.0, null, null, false, null),
            ),
            portionFactor = 1.0,
            duration = null,
        )

        r.h.controller.openRepeat(draft)

        assertTrue(r.h.meal.photos.isEmpty())
        assertTrue(r.h.meal.openingPhotos.isEmpty())
    }

    @Test
    fun noPhotoCanBeAddedOrRemovedWhileARequestRuns() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.pick()
        advanceUntilIdle()
        val kept = r.h.meal.photos.single()
        r.analysis.gate = CompletableDeferred()
        r.h.controller.onParseWithAi()
        advanceUntilIdle()
        assertTrue(r.h.meal.ai.inFlight)

        r.pick()
        r.h.controller.onPhotoRemoved(kept)
        advanceUntilIdle()

        assertEquals(listOf(kept), r.h.meal.photos)
        assertEquals(1, r.capture.captured.size)
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun aRefinementSendsTheCurrentPhotosAgain() = runMealFormTest {
        val r = rig()
        r.pick()
        advanceUntilIdle()
        r.analysis.inputs.clear()

        r.h.controller.onRefineTextChanged("half the portion")
        r.h.controller.onRefineSent()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertEquals(1, input.photoBytes.size)
        assertEquals("half the portion", input.clarification)
        assertTrue(input.isRefinement)
    }

    @Test
    fun anUnreadablePhotoGivesTheErrorLogsOnceAndKeepsTheForm() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.capture.result = PhotoCaptureResult.Unreadable(IOException("secret/path.jpg"))

        r.pick()
        advanceUntilIdle()

        assertEquals(MealAiFormError.PHOTO, r.h.meal.ai.error)
        assertTrue(r.h.meal.photos.isEmpty())
        assertFalse(r.h.meal.photoBusy)
        assertEquals("pea soup", r.h.meal.search.query)
        val record = r.h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_photo_unreadable"), record.eventCode)
        assertFalse(record.toString().contains("secret"))
    }

    @Test
    fun aStoreFailureKeepsTheFormAndTheStoreLogsItOnce() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.files.failure = PhotoStoreError.STORAGE_FAILED

        r.pick()
        advanceUntilIdle()

        assertEquals(MealAiFormError.PHOTO, r.h.meal.ai.error)
        assertTrue(r.h.meal.photos.isEmpty())
        assertEquals("pea soup", r.h.meal.search.query)
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aThrowingStoreIsLoggedOnceWithAnEventCodeOnly() = runMealFormTest {
        val r = rig()
        r.files.saveThrows = IllegalStateException("disk full at /data/secret.jpg")

        r.pick()
        advanceUntilIdle()

        assertEquals(MealAiFormError.PHOTO, r.h.meal.ai.error)
        val record = r.h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_photo_failed"), record.eventCode)
        assertFalse(record.toString().contains("secret"))
    }

    @Test
    fun aPhotoThatCannotBeReadBackStopsTheParseWithThePhotoError() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("pea soup")
        r.pick()
        advanceUntilIdle()
        r.files.files.clear()

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals(MealAiFormError.PHOTO, r.h.meal.ai.error)
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun cancellationIsRethrownNotTurnedIntoAnError() = runMealFormTest {
        val r = rig()
        r.capture.failure = CancellationException("stop")

        r.pick()
        advanceUntilIdle()

        assertNull(r.h.meal.ai.error)
        assertTrue(r.h.meal.photos.isEmpty())
        assertFalse(r.h.meal.photoBusy)
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aSheetClosedWhileAPhotoIsStoringDropsItAndNeverCallsTheModel() = runMealFormTest {
        val r = rig()
        r.capture.gate = CompletableDeferred()
        r.pick()
        advanceUntilIdle()

        r.h.controller.onClosed()
        r.capture.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.photos.isEmpty())
        assertTrue(r.analysis.inputs.isEmpty())
        assertTrue(r.files.files.isEmpty())
        assertEquals(1, r.files.deleted.size)
    }

    @Test
    fun aSheetClosedAndReopenedWhileAPhotoIsStoringDropsTheLateFile() = runMealFormTest {
        val r = rig()
        r.capture.gate = CompletableDeferred()
        r.pick()
        advanceUntilIdle()

        r.h.controller.onClosed()
        r.h.controller.onOpened(showFavourites = false)
        r.capture.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.photos.isEmpty())
        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals(1, r.files.deleted.size)
    }

    @Test
    fun aFormReopenedWhileAPhotoIsStoringDropsTheLateFile() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.capture.gate = CompletableDeferred()
        r.pick()
        advanceUntilIdle()

        r.h.controller.onOpened(showFavourites = false)
        r.capture.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.photos.isEmpty())
        assertEquals(r.files.deleted.size, 1)
    }
}
