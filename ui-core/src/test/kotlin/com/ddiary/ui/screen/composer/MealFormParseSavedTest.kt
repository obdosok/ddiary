package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MacroSource
import com.ddiary.mealai.MealAiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

/** T04.33 part 4: a meal saved without parsing (title, photos, no components) is parsed in the editor (canvas B4). */
class MealFormParseSavedTest {
    private class Rig(val h: MealControllerHarness, val access: FakeAiAccess, val analysis: FakeMealAiAnalysis)

    private val first = photoRef(1)
    private val second = photoRef(2)

    private fun TestScope.rig(ai: AiAvailability = AiAvailability.Ready): Rig {
        val access = FakeAiAccess(ai)
        val analysis = FakeMealAiAnalysis()
        val files = FakeMealPhotoStore().apply {
            files[first] = byteArrayOf(1)
            files[second] = byteArrayOf(2)
        }
        val h = createMealHarness(this).withPhotos(files, FakeMealPhotoCapture(), MealAiSupport(access, analysis))
        h.controller.onOpened(showFavourites = false)
        return Rig(h, access, analysis)
    }

    private fun Rig.openSaved(components: Boolean = false, photos: List<String> = listOf(first.value, second.value)) {
        val reading = storedMeal(
            text = "Pea soup",
            components = if (components) listOf(thirdsComponent()) else emptyList(),
        ).copy(photoRefs = photos)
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
    fun theParseRowIsOfferedOnlyForASavedMealWithNoComponents() = runMealFormTest {
        val r = rig()

        r.openSaved()
        assertEquals("Pea soup", r.h.meal.search.query)
        assertTrue(r.h.meal.components.isEmpty())
        assertTrue(r.h.controller.aiWired)

        r.openSaved(components = true)
        assertEquals("", r.h.meal.search.query)
        assertEquals(1, r.h.meal.components.size)
    }

    @Test
    fun parseSendsTheTitleAndThePhotosInOneRequestAndFillsTheFormInPlace() = runMealFormTest {
        val r = rig()
        r.openSaved()
        val time = r.h.store.current().time.selected

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertEquals("Pea soup", input.text)
        assertEquals(2, input.photoBytes.size)
        assertEquals(MacroSource.LLM, r.h.meal.components.single().macroSource)
        assertEquals("Pea soup", r.h.meal.description)
        assertEquals(listOf(first, second), r.h.meal.photos)
        assertEquals(time, r.h.store.current().time.selected)
        assertEquals(STORED_MEAL_ID, r.h.store.current().editingRecordId)
    }

    @Test
    fun aTitleEditedBeforeParsingIsTheSentTextAndTheSavedTitle() = runMealFormTest {
        val r = rig()
        r.openSaved()

        r.h.controller.onSearchChanged("Green pea soup")
        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        assertEquals("Green pea soup", r.analysis.inputs.single().text)
        assertEquals("Green pea soup", r.h.meal.description)
    }

    @Test
    fun saveUpdatesTheSameMealKeepsTimeAndPhotosAndMarksTheRequestSaved() = runMealFormTest {
        val r = rig()
        r.openSaved()
        val storedTime = r.h.store.current().time.selected
        r.h.controller.onParseWithAi()
        advanceUntilIdle()
        val hash = checkNotNull(r.h.meal.ai.current).requestHash

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertTrue(r.h.mealRepository.inserted.isEmpty())
        val saved = r.h.mealRepository.updated.single()
        assertEquals(STORED_MEAL_ID, saved.id)
        assertEquals(storedTime.utcEpochMs, saved.eventTime.utcEpochMs)
        assertEquals(listOf(first.value, second.value), saved.photoRefs)
        assertEquals("Pea soup", saved.meal.text)
        assertEquals(1, saved.meal.components.size)
        assertEquals(listOf(hash to STORED_MEAL_ID), r.analysis.marked)
    }

    @Test
    fun cancelAndCloseDropALateResult() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()
        r.openSaved()

        r.h.controller.onParseWithAi()
        runCurrent()
        assertTrue(r.h.meal.ai.inFlight)
        r.h.controller.onParseCancelled()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()
        assertFalse(r.h.meal.ai.inFlight)
        assertTrue(r.h.meal.components.isEmpty())

        r.analysis.gate = CompletableDeferred()
        r.h.controller.onParseWithAi()
        runCurrent()
        r.h.controller.onClosed()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(r.h.meal.components.isEmpty())
    }

    @Test
    fun aGateOpensWhenAiIsNotReadyAndNothingIsSent() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)
        r.openSaved()

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        assertEquals(MealAiGate.SetUp, r.h.meal.ai.gate)
        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals("Pea soup", r.h.meal.search.query)

        val consent = rig(AiAvailability.NeedsConsent("Provider", "api.example.com"))
        consent.openSaved()
        consent.h.controller.onParseWithAi()
        advanceUntilIdle()
        assertTrue(consent.h.meal.ai.gate is MealAiGate.Consent)
        assertTrue(consent.analysis.inputs.isEmpty())
    }

    @Test
    fun aFailureShowsTheBannerAndKeepsTheTitlePhotosAndTime() = runMealFormTest {
        val r = rig()
        r.analysis.responder = { failed(MealAiError.TransportFailure(null, "down")) }
        r.openSaved()

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        assertEquals(MealAiFormError.OFFLINE, r.h.meal.ai.error)
        assertEquals("Pea soup", r.h.meal.search.query)
        assertEquals("Pea soup", r.h.meal.description)
        assertTrue(r.h.meal.components.isEmpty())
        assertEquals(listOf(first, second), r.h.meal.photos)
        assertNull(r.h.meal.ai.current)
    }
}
