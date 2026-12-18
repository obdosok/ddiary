package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MacroSource
import com.ddiary.mealai.MealAnalysisInput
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

class MealFormAiRefineTest {
    private class Rig(val h: MealControllerHarness, val analysis: FakeMealAiAnalysis)

    private fun TestScope.parsed(): Rig {
        val analysis = FakeMealAiAnalysis()
        analysis.responder = { respond(listOf(eggs(2.0), eggs(1.0, name = "Toast"))) }
        val h = createMealHarness(this).withAi(MealAiSupport(FakeAiAccess(), analysis))
        h.controller.onOpened(showFavourites = false)
        h.controller.onSearchChanged("eggs and toast")
        h.controller.onParseWithAi()
        advanceUntilIdle()
        return Rig(h, analysis)
    }

    private fun Rig.refine(text: String) {
        h.controller.onRefineTextChanged(text)
        h.controller.onRefineSent()
    }

    @Test
    fun aRefinementSendsTheTextTheCurrentAiRowsAndTheTurnOnly() = runMealFormTest {
        val r = parsed()
        r.h.controller.onComponentAdded("Juice")
        val current = r.h.meal.components.filter { it.macroSource == MacroSource.LLM }
            .map { requireNotNull(it.toMealComponentOrNull()) }
        r.analysis.responder = { respond(listOf(eggs(3.0), eggs(1.0, name = "Toast"))) }

        r.refine("three eggs")
        advanceUntilIdle()

        val sent = r.analysis.inputs.last()
        val expected = MealAnalysisInput(text = "eggs and toast", previousDraft = current, clarification = "three eggs")
        assertEquals(expected, sent)
        assertTrue(sent.previousDraft.orEmpty().none { it.name == "Juice" })
    }

    @Test
    fun rowsUpdateInPlaceChangedRowsAreMarkedAndTheCardKeepsTheOldCarbs() = runMealFormTest {
        val r = parsed()
        val before = r.h.meal.components.map { it.key }
        val carbsBefore = r.h.meal.totalMacros.carbsGrams
        r.analysis.responder = { respond(listOf(eggs(3.0), eggs(1.0, name = "Toast"))) }

        r.refine("three eggs")
        advanceUntilIdle()

        val meal = r.h.meal
        assertEquals(before, meal.components.map { it.key })
        assertEquals(setOf(before.first()), meal.ai.changedKeys)
        assertEquals(carbsBefore, meal.ai.carbsBefore)
        assertEquals("three eggs", meal.ai.current?.turn)
        assertEquals(2, meal.ai.versions.size)
        assertEquals(1, meal.ai.refinementsSent)
        assertEquals("", meal.ai.refineText)
    }

    @Test
    fun undoGoesBackOneVersionAndTheTurnIsNotRefunded() = runMealFormTest {
        val r = parsed()
        val original = r.h.meal.components
        r.analysis.responder = { respond(listOf(eggs(3.0), eggs(1.0, name = "Toast"))) }
        r.refine("three eggs")
        advanceUntilIdle()

        r.h.controller.onRefineUndone()

        assertEquals(original.map { it.countExact }, r.h.meal.components.map { it.countExact })
        assertEquals(1, r.h.meal.ai.versions.size)
        assertNull(r.h.meal.ai.current?.turn)
        assertTrue(r.h.meal.ai.changedKeys.isEmpty())
        assertNull(r.h.meal.ai.carbsBefore)
        assertEquals(1, r.h.meal.ai.refinementsSent)
        assertFalse(r.h.meal.ai.canUndo)
    }

    @Test
    fun theFourthRefinementIsIgnored() = runMealFormTest {
        val r = parsed()
        repeat(3) { index ->
            r.analysis.responder = { respond(listOf(eggs(3.0 + index), eggs(1.0, name = "Toast"))) }
            r.refine("turn $index")
            advanceUntilIdle()
        }
        val calls = r.analysis.inputs.size

        r.refine("one more")
        advanceUntilIdle()

        assertFalse(r.h.meal.ai.canRefine)
        assertEquals(calls, r.analysis.inputs.size)
    }

    @Test
    fun theTurnIsCutAtThreeHundredCharactersAndABlankTurnSendsNothing() = runMealFormTest {
        val r = parsed()
        val calls = r.analysis.inputs.size

        r.h.controller.onRefineTextChanged("x".repeat(400))
        assertEquals(MealAnalysisInput.MAX_CLARIFICATION_LENGTH, r.h.meal.ai.refineText.length)
        r.refine("   ")
        advanceUntilIdle()

        assertEquals(calls, r.analysis.inputs.size)
    }

    @Test
    fun aRowWithAnInvalidValueOpensItInsteadOfSending() = runMealFormTest {
        val r = parsed()
        val key = r.h.meal.components.first().key
        r.h.controller.onComponentCountChanged(key, "abc")
        val calls = r.analysis.inputs.size

        r.refine("more")
        advanceUntilIdle()

        assertEquals(calls, r.analysis.inputs.size)
        assertEquals(key, r.h.meal.expandedKey)
        assertNotNull(r.h.meal.errors[key])
    }

    @Test
    fun aFailedRefinementKeepsTheDraftTheTurnAndTheCount() = runMealFormTest {
        val r = parsed()
        val rows = r.h.meal.components
        r.analysis.responder = { failed(com.ddiary.mealai.MealAiError.Refusal) }

        r.refine("three eggs")
        advanceUntilIdle()

        assertEquals(rows, r.h.meal.components)
        assertEquals(MealAiFormError.FAILED, r.h.meal.ai.error)
        assertEquals(0, r.h.meal.ai.refinementsSent)
        assertEquals("three eggs", r.h.meal.ai.refineText)
    }

    @Test
    fun aRefinementInFlightIgnoresASecondTapAndCancelKeepsTheRows() = runMealFormTest {
        val r = parsed()
        val rows = r.h.meal.components
        r.analysis.gate = CompletableDeferred()
        val calls = r.analysis.inputs.size

        r.refine("three eggs")
        runCurrent()
        assertTrue(r.h.meal.ai.refining)
        r.refine("four eggs")
        runCurrent()
        assertEquals(calls + 1, r.analysis.inputs.size)

        r.h.controller.onParseCancelled()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(rows, r.h.meal.components)
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun anAiRowCannotBeEditedWhileARefinementRunsAndANonAiRowEditSurvivesTheResult() = runMealFormTest {
        val r = parsed()
        r.h.controller.onComponentAdded("Juice")
        val juice = r.h.meal.components.single { it.macroSource == MacroSource.MANUAL }.key
        val egg = r.h.meal.components.first { it.macroSource == MacroSource.LLM }
        r.analysis.gate = CompletableDeferred()
        r.analysis.responder = { respond(listOf(eggs(3.0), eggs(1.0, name = "Toast"))) }

        r.refine("three eggs")
        runCurrent()
        r.h.controller.onComponentCountChanged(egg.key, "9")
        r.h.controller.onComponentRemoved(egg.key)
        r.h.controller.onUnitSelected(egg.key, "g")
        r.h.controller.onComponentCountChanged(juice, "7")
        assertEquals(egg, r.h.meal.components.first { it.key == egg.key })

        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        val meal = r.h.meal
        assertEquals("7", meal.components.single { it.key == juice }.countText)
        assertEquals(3.0, meal.components.first { it.key == egg.key }.countExact)
    }

    @Test
    fun undoIsIgnoredWhileSaving() = runMealFormTest {
        val r = parsed()
        r.analysis.responder = { respond(listOf(eggs(3.0), eggs(1.0, name = "Toast"))) }
        r.refine("three eggs")
        advanceUntilIdle()
        r.h.mealRepository.insertGate = CompletableDeferred()
        r.h.controller.onSaveClicked()
        runCurrent()
        assertTrue(r.h.meal.isSaving)
        val rows = r.h.meal.components

        r.h.controller.onRefineUndone()

        assertEquals(rows, r.h.meal.components)
        assertEquals(2, r.h.meal.ai.versions.size)
        r.h.mealRepository.insertGate?.complete(Unit)
        advanceUntilIdle()
    }
}
