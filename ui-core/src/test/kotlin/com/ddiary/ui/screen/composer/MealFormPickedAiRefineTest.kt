package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MealRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** T10.90: refining a new meal whose AI components came from a past meal or the library (UI spec 0003 2a). */
@OptIn(ExperimentalCoroutinesApi::class)
class MealFormPickedAiRefineTest {
    private class Rig(val h: MealControllerHarness, val files: FakeMealPhotoStore, val analysis: FakeMealAiAnalysis)

    private fun TestScope.rig(): Rig {
        val files = FakeMealPhotoStore()
        val analysis = FakeMealAiAnalysis()
        val h = createMealHarness(this)
            .withPhotos(files, FakeMealPhotoCapture(), MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis))
        h.controller.onOpened(showFavourites = false)
        analysis.responder = { respond(listOf(eggs(3.0))) }
        return Rig(h, files, analysis)
    }

    private fun Rig.pickBreakfast() = h.controller.onSearchMealPicked(
        MealRecord(text = "Egg breakfast", components = listOf(thirdsComponent(), eggs())),
    )

    private fun TestScope.refine(rig: Rig, text: String = "three eggs") {
        rig.h.controller.onRefineTextChanged(text)
        rig.h.controller.onRefineSent()
        advanceUntilIdle()
    }

    @Test
    fun theFirstTurnSendsTheNamePhotosAndAiRowsOnlyAndUndoReturnsToThem() = runMealFormTest {
        val r = rig()
        r.pickBreakfast()
        val photo = photoRef(1)
        r.files.files[photo] = byteArrayOf(1, 2, 3)
        r.h.store.updateMeal { it.copy(photos = listOf(photo)) }
        val before = r.h.meal.components

        refine(r)

        val input = r.analysis.inputs.single()
        assertEquals("Egg breakfast", input.text)
        assertEquals(1, input.photoBytes.size)
        assertEquals(listOf("Boiled egg"), input.previousDraft?.map { it.name })
        assertEquals("three eggs", input.clarification)
        assertEquals(before.first(), r.h.meal.components.first())
        assertEquals(3.0, r.h.meal.components.last().countExact)
        assertEquals("Egg breakfast", r.h.meal.description)
        assertEquals(1, r.h.meal.ai.refinementsSent)

        r.h.controller.onRefineUndone()

        assertEquals(before, r.h.meal.components)
    }

    @Test
    fun aMealWithoutANameSendsTheAiRowNamesAndKeepsItsAutomaticName() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchComponentPicked(thirdsComponent())
        r.h.controller.onSearchComponentPicked(eggs())

        refine(r)

        assertEquals("Boiled egg", r.analysis.inputs.single().text)
        assertEquals("", r.h.meal.description)
    }

    @Test
    fun anotherPickBeforeTheFirstTurnIsSentToo() = runMealFormTest {
        val r = rig()
        r.pickBreakfast()
        r.h.controller.onSearchComponentPicked(eggs(name = "Fried egg"))

        refine(r)

        assertEquals(listOf("Boiled egg", "Fried egg"), r.analysis.inputs.single().previousDraft?.map { it.name })
    }

    @Test
    fun aNameTypedBeforeTheFirstTurnIsTheOneSent() = runMealFormTest {
        val r = rig()
        r.pickBreakfast()
        r.h.store.updateMeal { it.copy(description = "Brunch") }

        refine(r)

        assertEquals("Brunch", r.analysis.inputs.single().text)
    }

    @Test
    fun anAiRowPickedAfterTheDraftIsGoneIsNotSentWithTheOldText() = runMealFormTest {
        val r = rig()
        r.pickBreakfast()
        refine(r)
        r.h.controller.onComponentRemoved(r.h.meal.components.last().key)
        r.h.controller.onSearchComponentPicked(eggs(name = "Fried egg"))
        r.h.controller.onDescriptionChanged("Fried egg")

        refine(r, "two eggs")

        assertEquals("Fried egg", r.analysis.inputs.last().text)
        assertEquals(listOf("Fried egg"), r.analysis.inputs.last().previousDraft?.map { it.name })
        assertEquals(1, r.h.meal.ai.refinementsSent)
    }

    @Test
    fun aMealWithoutAiRowsSendsNothing() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchComponentPicked(thirdsComponent())

        refine(r)

        assertEquals(0, r.analysis.inputs.size)
        assertNull(r.h.meal.ai.current)
    }
}
