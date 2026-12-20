package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

/** T04.45: the refine line in the editor of a saved meal with AI rows, and the Send button's rules. */
class MealFormEditorAiTest {
    private class Rig(val h: MealControllerHarness, val files: FakeMealPhotoStore, val analysis: FakeMealAiAnalysis)

    private fun TestScope.rig(): Rig {
        val files = FakeMealPhotoStore()
        val analysis = FakeMealAiAnalysis()
        val h = createMealHarness(this)
            .withPhotos(files, FakeMealPhotoCapture(), MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis))
        h.controller.onOpened(showFavourites = false)
        return Rig(h, files, analysis)
    }

    private fun Rig.openEditor(components: List<MealComponent>, photos: List<String> = emptyList()) {
        val reading = storedMeal(text = "Egg breakfast", components = components).copy(photoRefs = photos)
        h.mealRepository.seed(reading)
        val time = EventTime(reading.eventTime.utcEpochMs, utcOffsetSeconds = 0)
        h.store.update {
            it.copy(
                editingRecordId = reading.id,
                time = TimeChipState(anchor = time, opening = time, selected = time, editing = true),
                meal = h.controller.prefill(reading),
            )
        }
    }

    private fun Rig.refine(text: String = "three eggs") {
        h.controller.onRefineTextChanged(text)
        h.controller.onRefineSent()
    }

    @Test
    fun anEditorWithAiRowsOpensWithTheSavedRowsAsTheFirstVersionAndIsNotDirty() = runMealFormTest {
        val r = rig()
        r.openEditor(listOf(eggs()))

        val ai = r.h.meal.ai
        assertEquals("Egg breakfast", ai.sourceText)
        assertEquals(0, ai.refinementsSent)
        assertTrue(ai.current?.isSavedRows == true)
        assertFalse(ai.canUndo)
        assertFalse(r.h.meal.differsFromOpening())
    }

    @Test
    fun anEditorWithoutAiRowsHasNoDraft() = runMealFormTest {
        val r = rig()
        r.openEditor(listOf(thirdsComponent()))

        assertNull(r.h.meal.ai.current)
        r.refine()
        advanceUntilIdle()
        assertTrue(r.analysis.inputs.isEmpty())
    }

    @Test
    fun aTurnSendsTheNameThePhotosAndTheSavedAiRowsAndUndoGoesBackToThem() = runMealFormTest {
        val r = rig()
        val photo = photoRef(1)
        r.files.files[photo] = byteArrayOf(1, 2, 3)
        r.openEditor(listOf(thirdsComponent(), eggs()), photos = listOf(photo.value))
        val saved = r.h.meal.components

        r.analysis.responder = { respond(listOf(eggs(3.0))) }
        r.refine()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertEquals("Egg breakfast", input.text)
        assertEquals(1, input.photoBytes.size)
        assertEquals(listOf("Boiled egg"), input.previousDraft?.map { it.name })
        assertEquals("three eggs", input.clarification)
        assertEquals(1, r.h.meal.ai.refinementsSent)
        assertEquals("Oats", r.h.meal.components.first().nameText)
        assertEquals(3.0, r.h.meal.components.last().countExact)

        r.h.controller.onRefineUndone()

        assertEquals(saved, r.h.meal.components)
        assertTrue(r.h.meal.ai.current?.isSavedRows == true)
    }

    @Test
    fun savingWithTheSavedRowsCurrentMarksNoRequestAndSavingAfterATurnMarksItsHash() = runMealFormTest {
        val r = rig()
        r.openEditor(listOf(eggs()))
        r.h.controller.onRefineUndone()
        r.h.store.updateMeal { it.copy(portionFactor = 2.0) }

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals(1, r.h.mealRepository.updated.size)
        assertTrue(r.analysis.marked.isEmpty())
    }

    @Test
    fun theSendRulesHoldInTheEditorAfterThreeTurns() = runMealFormTest {
        val r = rig()
        r.openEditor(listOf(eggs()))
        repeat(3) {
            r.refine("turn $it")
            advanceUntilIdle()
        }
        assertEquals(3, r.analysis.inputs.size)
        assertFalse(r.h.meal.ai.canSend("one more"))

        r.refine("one more")
        advanceUntilIdle()

        assertEquals(3, r.analysis.inputs.size)
    }

    @Test
    fun aSecondSendWhileATurnRunsIsIgnored() = runMealFormTest {
        val r = rig()
        r.openEditor(listOf(eggs()))
        r.analysis.gate = CompletableDeferred()

        r.refine("first")
        runCurrent()
        assertTrue(r.h.meal.ai.inFlight)
        r.refine("second")
        runCurrent()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, r.analysis.inputs.size)
        assertEquals(1, r.h.meal.ai.refinementsSent)
        assertNotNull(r.h.meal.ai.current?.turn)
    }

    @Test
    fun aMealWithAiRowsButNoAiWiringKeepsNoSeed() = runMealFormTest {
        val h = createMealHarness(this)
        val reading = storedMeal(components = listOf(eggs()))
        val meal = h.controller.prefill(reading)

        assertNull(meal.ai.current)
        assertEquals(MacroSource.LLM, meal.components.single().macroSource)
    }
}
