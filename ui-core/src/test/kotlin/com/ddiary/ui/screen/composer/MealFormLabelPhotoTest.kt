package com.ddiary.ui.screen.composer

import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.mealai.MealAnalysisMode
import com.ddiary.ui.barcode.MealBarcodeSupport
import com.ddiary.ui.photo.PhotoCaptureResult
import com.ddiary.ui.photo.PhotoSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle

/** T04.34: "Photo of the nutrition table": the camera picture goes to the model alone, in label mode. */
class MealFormLabelPhotoTest {
    private class Rig(
        val h: MealControllerHarness,
        val files: FakeMealPhotoStore,
        val capture: FakeMealPhotoCapture,
        val access: FakeAiAccess,
        val analysis: FakeMealAiAnalysis,
    )

    private fun label(name: String = "Muesli") = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.1, fatGrams = 0.07),
        macroSource = MacroSource.LABEL,
    )

    private fun TestScope.rig(ai: AiAvailability = AiAvailability.Ready): Rig {
        val files = FakeMealPhotoStore()
        val capture = FakeMealPhotoCapture()
        val access = FakeAiAccess(ai)
        val analysis = FakeMealAiAnalysis().also { it.responder = { respond(listOf(label())) } }
        val h = createMealHarness(this)
            .withPhotos(files, capture, MealAiSupport(access, analysis))
            .withBarcode(
                MealBarcodeSupport(FakeBarcodeScanner(), FakeBarcodeLookup(), FakeBarcodeNoteStore()),
            )
        h.controller.onOpened(showFavourites = false)
        h.controller.onLabelSheetOpened()
        return Rig(h, files, capture, access, analysis)
    }

    private fun Rig.pick() = h.controller.onLabelPhotoPicked(PhotoSource("content://label", true))

    @Test
    fun theLabelPhotoGoesAloneInLabelModeAndBecomesOneLabelComponent() = runMealFormTest {
        val r = rig()
        r.h.controller.onSearchChanged("")

        r.pick()
        advanceUntilIdle()

        val input = r.analysis.inputs.single()
        assertEquals(MealAnalysisMode.LABEL, input.mode)
        assertEquals(1, input.photoBytes.size)
        assertNull(input.text)
        val draft = r.h.meal.components.single()
        assertEquals(MacroSource.LABEL, draft.macroSource)
        assertEquals("Muesli", draft.nameText)
        assertTrue(draft.per100g)
        assertEquals("60", draft.carbsText)
        assertTrue(r.h.meal.photos.isEmpty())
        assertTrue(r.files.files.isEmpty())
        assertFalse(r.h.meal.ai.inFlight)
        assertFalse(r.h.meal.barcode.sheetOpen)
        assertFalse(r.h.meal.hasAiComponent)
        assertTrue(r.h.meal.hasCheckedValue)
    }

    @Test
    fun anotherComponentIsKeptNextToTheLabelComponent() = runMealFormTest {
        val r = rig()
        r.h.controller.onComponentAdded("Bread")

        r.pick()
        advanceUntilIdle()

        assertEquals(listOf("Bread", "Muesli"), r.h.meal.components.map { it.nameText })
    }

    @Test
    fun withoutASetUpAiTheGateShowsAndNothingIsSent() = runMealFormTest {
        val r = rig(AiAvailability.NotSetUp)

        r.pick()
        advanceUntilIdle()

        assertEquals(MealAiGate.SetUp, r.h.meal.ai.gate)
        assertTrue(r.analysis.inputs.isEmpty())
        assertTrue(r.h.meal.components.isEmpty())
    }

    @Test
    fun consentThenRunsTheSameLabelRequest() = runMealFormTest {
        val r = rig(AiAvailability.NeedsConsent("Provider", "api.example.com"))

        r.pick()
        advanceUntilIdle()
        assertTrue(r.h.meal.ai.gate is MealAiGate.Consent)

        r.h.controller.onAiConsentAgreed()
        advanceUntilIdle()

        assertEquals(MealAnalysisMode.LABEL, r.analysis.inputs.single().mode)
        assertEquals(MacroSource.LABEL, r.h.meal.components.single().macroSource)
    }

    @Test
    fun cancellingParsingDropsALateResult() = runMealFormTest {
        val r = rig()
        r.analysis.gate = CompletableDeferred()

        r.pick()
        advanceUntilIdle()
        assertTrue(r.h.meal.ai.inFlight)
        r.h.controller.onParseCancelled()
        r.analysis.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.h.meal.components.isEmpty())
        assertFalse(r.h.meal.ai.inFlight)
    }

    @Test
    fun closingTheFormWhileThePhotoIsReadDropsItBeforeAnyRequest() = runMealFormTest {
        val r = rig()
        r.capture.gate = CompletableDeferred()

        r.pick()
        advanceUntilIdle()
        r.h.controller.onClosed()
        r.capture.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(r.analysis.inputs.isEmpty())
        assertTrue(r.h.meal.components.isEmpty())
    }

    @Test
    fun anUnreadablePhotoShowsThePhotoErrorAndSendsNothing() = runMealFormTest {
        val r = rig()
        r.capture.result = PhotoCaptureResult.Unreadable()

        r.pick()
        advanceUntilIdle()

        assertEquals(MealAiFormError.PHOTO, r.h.meal.ai.error)
        assertTrue(r.analysis.inputs.isEmpty())
        assertFalse(r.h.meal.photoBusy)
    }
}
