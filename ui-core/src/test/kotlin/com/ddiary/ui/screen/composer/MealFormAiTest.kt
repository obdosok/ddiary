package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.common.Severity
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MacroSource
import com.ddiary.mealai.MealAiError
import com.ddiary.mealai.MealAnalysisInput
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class MealFormAiTest {
    private class Rig(val h: MealControllerHarness, val access: FakeAiAccess, val analysis: FakeMealAiAnalysis)

    private fun TestScope.rig(state: AiAvailability = AiAvailability.Ready): Rig {
        val access = FakeAiAccess(state)
        val analysis = FakeMealAiAnalysis()
        val h = createMealHarness(this).withAi(MealAiSupport(access, analysis))
        h.controller.onOpened(showFavourites = false)
        return Rig(h, access, analysis)
    }

    private fun Rig.type(text: String = "two boiled eggs") {
        h.controller.onSearchChanged(text)
    }

    private fun Rig.parse(text: String = "two boiled eggs") {
        type(text)
        h.controller.onParseWithAi()
    }

    @Test
    fun parseSendsOnlyTheTypedTextWhateverElseTheFormHolds() = runMealFormTest {
        val r = rig()
        r.h.controller.onComponentAdded("Toast")
        r.h.store.update { it.copy(glucose = it.glucose.copy(valueText = "7.2")) }
        r.type()

        r.h.controller.onParseWithAi()
        advanceUntilIdle()

        assertEquals(listOf(MealAnalysisInput(text = "two boiled eggs")), r.analysis.inputs)
        val input = r.analysis.inputs.single()
        assertNull(input.previousDraft)
        assertNull(input.clarification)
    }

    @Test
    fun aSingleFoodTextGivesOneAiComponentAndTheTextStaysTheName() = runMealFormTest {
        val r = rig()

        r.parse()
        advanceUntilIdle()

        val meal = r.h.meal
        assertEquals(listOf("Boiled egg"), meal.components.map { it.nameText })
        assertEquals(MacroSource.LLM, meal.components.single().macroSource)
        assertEquals("two boiled eggs", meal.description)
        assertTrue(meal.hasAiComponent)
        assertFalse(meal.search.active)
        assertFalse(meal.ai.inFlight)
        assertEquals(1, meal.ai.versions.size)
        assertEquals("assumed 2 eggs", meal.ai.current?.notes)
    }

    @Test
    fun aNewAiResultReplacesTheEarlierAiRowsAndKeepsTheOthers() = runMealFormTest {
        val r = rig()
        r.h.controller.onComponentAdded("Toast")
        r.parse()
        advanceUntilIdle()
        r.analysis.responder = { respond(listOf(eggs(name = "Omelette"))) }

        r.parse("omelette")
        advanceUntilIdle()

        assertEquals(listOf("Toast", "Omelette"), r.h.meal.components.map { it.nameText })
        assertEquals(1, r.h.meal.ai.versions.size)
        assertEquals("omelette", r.h.meal.ai.sourceText)
    }

    @Test
    fun aBlankFieldOrAMissingWiringSendsNothing() = runMealFormTest {
        val r = rig()
        r.h.controller.onParseWithAi()
        r.type("   ")
        r.h.controller.onParseWithAi()
        advanceUntilIdle()
        val bare = createMealHarness(this).also { it.controller.onOpened(showFavourites = false) }
        bare.controller.onSearchChanged("egg")
        bare.controller.onParseWithAi()
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertFalse(bare.meal.ai.inFlight)
    }

    @Test
    fun textOverTheBoundIsRefusedBeforeAnyCall() = runMealFormTest {
        val r = rig()

        r.parse("e".repeat(MealAnalysisInput.MAX_TEXT_LENGTH + 1))
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals(MealAiFormError.FAILED, r.h.meal.ai.error)
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun notSetUpOpensTheSetUpGateWithoutACall() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)

        r.parse()
        advanceUntilIdle()

        assertEquals(MealAiGate.SetUp, r.h.meal.ai.gate)
        assertTrue(r.analysis.inputs.isEmpty())
        assertFalse(r.h.meal.ai.inFlight)
        assertEquals("two boiled eggs", r.h.meal.search.query)

        r.h.controller.onAiGateDismissed()
        assertNull(r.h.meal.ai.gate)
    }

    @Test
    fun aMissingConsentAsksFirstAndAgreeRunsTheParse() = runMealFormTest {
        val r = rig(AiAvailability.NeedsConsent("Provider", "api.example.com"))

        r.parse()
        advanceUntilIdle()
        assertEquals(MealAiGate.Consent("Provider", "api.example.com"), r.h.meal.ai.gate)
        assertTrue(r.analysis.inputs.isEmpty())

        r.h.controller.onAiConsentAgreed()
        advanceUntilIdle()

        assertEquals(listOf("api.example.com"), r.access.agreed)
        assertEquals(1, r.analysis.inputs.size)
        assertNull(r.h.meal.ai.gate)
        assertTrue(r.h.meal.hasAiComponent)
    }

    @Test
    fun aChangedProviderAfterTheDialogAsksAgainInsteadOfCalling() = runMealFormTest {
        val r = rig(AiAvailability.NeedsConsent("Provider", "old.example.com"))
        r.parse()
        advanceUntilIdle()
        r.access.agreeResult = false
        r.access.state = AiAvailability.NeedsConsent("Other", "new.example.com")

        r.h.controller.onAiConsentAgreed()
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertEquals(MealAiGate.Consent("Other", "new.example.com"), r.h.meal.ai.gate)
    }

    @Test
    fun notNowOnConsentKeepsTheFormAndSendsNothing() = runMealFormTest {
        val r = rig(AiAvailability.NeedsConsent("Provider", "api.example.com"))
        r.parse()
        advanceUntilIdle()

        r.h.controller.onAiGateDismissed()
        r.h.controller.onAiConsentAgreed()
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertTrue(r.access.agreed.isEmpty())
        assertEquals("two boiled eggs", r.h.meal.search.query)
    }

    @Test
    fun aClientThatCannotBeBuiltOpensTheSetUpGate() = runMealFormTest {
        val r = rig()
        r.analysis.responder = { MealAiResponse.NotReady }

        r.parse()
        advanceUntilIdle()

        assertEquals(MealAiGate.SetUp, r.h.meal.ai.gate)
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun aSecondParseWhileOneRunsIsIgnoredAndSaveIsOff() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()
        r.h.controller.onComponentAdded("Toast")
        r.parse()
        runCurrent()
        assertTrue(r.h.meal.ai.inFlight)

        r.h.controller.onParseWithAi()
        r.h.controller.onSaveClicked()
        runCurrent()

        assertEquals(1, r.analysis.inputs.size)
        assertTrue(r.h.mealRepository.inserted.isEmpty())
        assertFalse(r.h.meal.isSaving)
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun cancelStopsTheCallDropsALateResultAndKeepsEveryValue() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()
        r.h.controller.onComponentAdded("Toast")
        r.parse()
        runCurrent()

        r.h.controller.onParseCancelled()
        runCurrent()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.analysis.cancelled)
        assertFalse(r.h.meal.ai.inFlight)
        assertEquals(listOf("Toast"), r.h.meal.components.map { it.nameText })
        assertEquals("two boiled eggs", r.h.meal.search.query)
        assertNull(r.h.meal.ai.error)
        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun closingTheSheetOrReopeningTheFormCancelsTheCall() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()
        r.parse()
        runCurrent()

        r.h.controller.onClosed()
        runCurrent()
        assertTrue(r.analysis.cancelled)

        r.analysis.cancelled = false
        r.h.controller.onOpened(showFavourites = false)
        r.parse()
        runCurrent()
        r.h.controller.onOpened(showFavourites = false)
        runCurrent()
        assertTrue(r.analysis.cancelled)
        assertEquals(MealAiState(), r.h.meal.ai)
    }

    @Test
    fun aResultThatArrivesAfterANewSessionIsDropped() = runMealFormTest {
        val r = rig()
        val gate = CompletableDeferred<Unit>()
        r.analysis.gate = gate
        r.parse()
        runCurrent()

        r.h.controller.onOpened(showFavourites = false)
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.components.isEmpty())
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun savingMarksTheCachedRequestAndOnlyWhileAnAiRowIsInTheMeal() = runMealFormTest {
        val r = rig()
        r.parse()
        advanceUntilIdle()
        val hash = requireNotNull(r.h.meal.ai.current).requestHash

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals(listOf(hash to r.h.mealRepository.inserted.single().id), r.analysis.marked)
    }

    @Test
    fun aMealWithoutAnAiRowIsNotMarked() = runMealFormTest {
        val r = rig()
        r.parse()
        advanceUntilIdle()
        r.h.controller.onComponentRemoved(r.h.meal.components.single().key)
        r.h.controller.onComponentAdded("Toast")

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertTrue(r.analysis.marked.isEmpty())
    }

    @Test
    fun aFailedMarkIsLoggedOnceAndTheSaveStillCompletes() = runMealFormTest {
        val r = rig()
        r.parse()
        advanceUntilIdle()
        r.analysis.markFailure = IOException("cache gone")

        r.h.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals(1, r.h.mealRepository.inserted.size)
        assertEquals(listOf(LogEventCode("ui.meal_ai_mark_saved_failed")), r.h.logger.records.map { it.eventCode })
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceWithoutMealTextAndKeepsTheForm() = runMealFormTest {
        val r = rig()
        r.analysis.responder = { throw IllegalStateException("two boiled eggs leaked") }
        r.h.controller.onComponentAdded("Toast")

        r.parse()
        advanceUntilIdle()

        val record = r.h.logger.records.single()
        assertEquals(LogEventCode("ui.meal_ai_failed"), record.eventCode)
        assertFalse(record.toString().contains("boiled"))
        assertEquals(MealAiFormError.FAILED, r.h.meal.ai.error)
        assertEquals(listOf("Toast"), r.h.meal.components.map { it.nameText })
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun aCancellationFromTheCallIsRethrownNotLoggedOrShownAsAnError() = runMealFormTest {
        val r = rig()
        r.analysis.responder = { throw CancellationException("stop") }

        r.parse()
        advanceUntilIdle()

        assertTrue(r.h.logger.records.isEmpty())
        assertNull(r.h.meal.ai.error)
    }

    @Test
    fun eachErrorKindMapsToItsBannerAndLogsItsCodeOnceWithoutTheReason() = runMealFormTest {
        val cases = listOf(
            Triple(MealAiError.TransportFailure(null, "timeout"), MealAiFormError.OFFLINE, "no_response"),
            Triple(MealAiError.TransportFailure(408, "slow"), MealAiFormError.OFFLINE, "http_408"),
            Triple(MealAiError.TransportFailure(500, "down"), MealAiFormError.OFFLINE, "http_500"),
            Triple(MealAiError.TransportFailure(503, "down"), MealAiFormError.OFFLINE, "http_503"),
            Triple(MealAiError.TransportFailure(429, "slow"), MealAiFormError.LIMIT, "http_429"),
            Triple(MealAiError.TransportFailure(402, "credit"), MealAiFormError.LIMIT, "http_402"),
            Triple(MealAiError.TransportFailure(401, "key"), MealAiFormError.KEY, "http_401"),
            Triple(MealAiError.TransportFailure(403, "key"), MealAiFormError.KEY, "http_403"),
            Triple(MealAiError.TransportFailure(404, "model"), MealAiFormError.MODEL, "http_404"),
            Triple(MealAiError.TransportFailure(400, "bad"), MealAiFormError.FAILED, "http_400"),
            Triple(MealAiError.Refusal, MealAiFormError.FAILED, "refusal"),
            Triple(MealAiError.ContractViolation("schema"), MealAiFormError.FAILED, "contract_violation"),
            Triple(MealAiError.DosingAdviceRejected("dose"), MealAiFormError.FAILED, "dosing_advice_rejected"),
            Triple(MealAiError.Truncated, MealAiFormError.FAILED, "truncated"),
            Triple(MealAiError.ToolLoopLimitExceeded, MealAiFormError.FAILED, "tool_loop_limit"),
            Triple(MealAiError.CallBudgetExceeded, MealAiFormError.FAILED, "call_budget"),
        )
        for ((error, expected, kind) in cases) {
            val r = rig()
            r.analysis.responder = { failed(error) }
            r.h.controller.onComponentAdded("Toast")

            r.parse()
            advanceUntilIdle()

            assertEquals(expected, r.h.meal.ai.error, error.toString())
            assertEquals("Provider", r.h.meal.ai.providerName)
            assertEquals("model-x", r.h.meal.ai.model)
            assertEquals(listOf("Toast"), r.h.meal.components.map { it.nameText })
            assertEquals("two boiled eggs", r.h.meal.search.query)
            assertFalse(r.h.meal.ai.inFlight)
            val record = r.h.logger.records.single()
            assertEquals(LogEventCode("ui.meal_ai_failed.$kind"), record.eventCode)
            assertEquals(Severity.WARN, record.severity)
            assertNull(record.error)
            val text = record.toString()
            listOf("timeout", "slow", "down", "credit", "schema", "dose", "model-x", "Provider").forEach {
                assertFalse(text.contains(it), it)
            }

            r.h.controller.onAiErrorDismissed()
            assertNull(r.h.meal.ai.error)
        }
    }

    @Test
    fun aSuccessLogsNothing() = runMealFormTest {
        val r = rig()
        r.parse()
        advanceUntilIdle()

        assertTrue(r.h.logger.records.isEmpty())
    }

    @Test
    fun aCancelledRequestThatWouldHaveFailedIsNotLogged() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()
        r.analysis.responder = { failed(MealAiError.TransportFailure(404, "model")) }
        r.parse()
        runCurrent()

        r.h.controller.onParseCancelled()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.logger.records.isEmpty())
        assertNull(r.h.meal.ai.error)
    }
}
