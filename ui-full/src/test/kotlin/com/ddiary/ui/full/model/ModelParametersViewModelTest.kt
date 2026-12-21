package com.ddiary.ui.full.model

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ModelParametersViewModelTest {
    private val logger = RecordingLogger()

    private fun TestScope.viewModel(port: FakeModelParametersPort) = ModelParametersViewModel(
        port = port,
        formatter = GlucoseFormatter(Locale.US, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = Locale.US,
        idGenerator = SequentialIdGenerator(),
        clock = FixedClock(1L),
        logger = logger,
    ).also { advanceUntilIdle() }

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun ModelParametersViewModel.type(text: String, duration: String? = null) {
        onTextChanged(text)
        duration?.let(::onDurationChanged)
    }

    @Test
    fun mirrorsTheModelOfThePort() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        assertEquals(sampleModel, viewModel.state.value.model)
        val next = sampleModel.copy(bodyWeightKg = null)
        port.emit(next)
        advanceUntilIdle()
        assertEquals(next, viewModel.state.value.model)
    }

    @Test
    fun aFailedReadShowsTheErrorAndRetryLoadsAgain() = runViewModelTest {
        val port = FakeModelParametersPort().apply { loadFailure = IllegalStateException("db") }
        val viewModel = viewModel(port)
        assertTrue(viewModel.state.value.loadFailed)
        assertNull(viewModel.state.value.model)
        assertEquals(1, logger.records.size)

        port.loadFailure = null
        viewModel.onRetry()
        advanceUntilIdle()
        assertEquals(false, viewModel.state.value.loadFailed)
        assertEquals(sampleModel, viewModel.state.value.model)
    }

    @Test
    fun weightBoundariesAreCheckedBeforeAnyPortCall() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        for (text in listOf("19.9", "300.1", "0", "-5", "abc", "19.94")) {
            viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
            viewModel.type(text)
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals(ModelFieldError.WEIGHT_RANGE, viewModel.state.value.dialog?.error, text)
        }
        assertTrue(port.calls.isEmpty())
        for ((text, kg) in listOf("20" to 20.0, "300" to 300.0, "70,55" to 70.6)) {
            viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
            viewModel.type(text)
            viewModel.onSave()
            advanceUntilIdle()
            assertEquals("weight $kg", port.calls.last())
            assertNull(viewModel.state.value.dialog)
        }
    }

    @Test
    fun anEmptyWeightClearsItAndClearDoesToo() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        assertEquals("80.0", viewModel.state.value.dialog?.text)
        viewModel.type("")
        viewModel.onSave()
        advanceUntilIdle()
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.onClearOrUseDefault()
        advanceUntilIdle()
        assertEquals(listOf("weight null", "weight null"), port.calls)
    }

    @Test
    fun isfInMgDlIsStoredAsTyped() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Isf, DisplayUnit.MG_DL)
        assertEquals("", viewModel.state.value.dialog?.text)
        viewModel.type("45")
        viewModel.onSave()
        advanceUntilIdle()
        assertEquals(listOf("isf 45.0"), port.calls)
    }

    @Test
    fun isfInMmolLIsConvertedToMgDl() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Isf, DisplayUnit.MMOL_L)
        viewModel.type("2.2")
        viewModel.onSave()
        advanceUntilIdle()
        assertEquals(listOf("isf ${2.2 * 18.0182}"), port.calls)
    }

    @Test
    fun zeroNegativeAndTextAreRefusedForIsfAndCarbFactor() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        for (text in listOf("0", "-1", "x", "0.0")) {
            viewModel.onOpen(ModelDialogTarget.Isf, DisplayUnit.MG_DL)
            viewModel.type(text)
            viewModel.onSave()
            assertEquals(ModelFieldError.NOT_POSITIVE, viewModel.state.value.dialog?.error, text)
            viewModel.onOpen(ModelDialogTarget.CarbFactor, DisplayUnit.MMOL_L)
            viewModel.type(text)
            viewModel.onSave()
            assertEquals(ModelFieldError.NOT_POSITIVE, viewModel.state.value.dialog?.error, text)
        }
        advanceUntilIdle()
        assertTrue(port.calls.isEmpty())
    }

    @Test
    fun anUnchangedManualValueIsStoredExactlyNotRounded() = runViewModelTest {
        val manual = sampleModel.copy(carbFactor = ResolvedValue(3.425, ModelOrigin.MANUAL))
        val port = FakeModelParametersPort(manual)
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.CarbFactor, DisplayUnit.MG_DL)
        assertEquals("3", viewModel.state.value.dialog?.text)
        viewModel.onSave()
        advanceUntilIdle()
        assertEquals(listOf("carb 3.425"), port.calls)
    }

    @Test
    fun useDefaultClearsTheManualValues() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Isf, DisplayUnit.MG_DL)
        viewModel.onClearOrUseDefault()
        advanceUntilIdle()
        viewModel.onOpen(ModelDialogTarget.CarbFactor, DisplayUnit.MG_DL)
        viewModel.onClearOrUseDefault()
        advanceUntilIdle()
        viewModel.onOpen(ModelDialogTarget.Timing("fiasp"), DisplayUnit.MG_DL)
        viewModel.onClearOrUseDefault()
        advanceUntilIdle()
        assertEquals(listOf("isf null", "carb null", "clear fiasp"), port.calls)
    }

    @Test
    fun timingNeedsWholeMinutesAndPeakBelowHalfTheDuration() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Timing("fiasp"), DisplayUnit.MG_DL)
        assertEquals("55", viewModel.state.value.dialog?.text)
        assertEquals("300", viewModel.state.value.dialog?.durationText)
        for ((peak, duration) in listOf("150" to "300", "151" to "300")) {
            viewModel.type(peak, duration)
            viewModel.onSave()
            assertEquals(ModelFieldError.TIMING_ORDER, viewModel.state.value.dialog?.durationError, peak)
        }
        viewModel.type("0", "300")
        viewModel.onSave()
        assertEquals(ModelFieldError.NOT_POSITIVE, viewModel.state.value.dialog?.error)
        viewModel.type("55.5", "300")
        viewModel.onSave()
        assertEquals(ModelFieldError.NOT_POSITIVE, viewModel.state.value.dialog?.error)
        viewModel.type("55", "")
        viewModel.onSave()
        assertEquals(ModelFieldError.NOT_POSITIVE, viewModel.state.value.dialog?.durationError)
        advanceUntilIdle()
        assertTrue(port.calls.isEmpty())

        viewModel.type("149", "300")
        viewModel.onSave()
        advanceUntilIdle()
        assertEquals(listOf("timing fiasp 149.0 300.0"), port.calls)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun editingClearsTheFieldMessage() = runViewModelTest {
        val viewModel = viewModel(FakeModelParametersPort())
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.type("5")
        viewModel.onSave()
        assertNotNull(viewModel.state.value.dialog?.error)
        viewModel.type("50")
        assertNull(viewModel.state.value.dialog?.error)
    }

    @Test
    fun aSuccessfulSaveClosesTheDialogAndSendsSaved() = runViewModelTest {
        val viewModel = viewModel(FakeModelParametersPort())
        val effects = mutableListOf<ModelParametersEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.type("70")
        viewModel.onSave()
        advanceUntilIdle()
        assertNull(viewModel.state.value.dialog)
        assertEquals(listOf(ModelParametersEffect.Saved), effects)
    }

    @Test
    fun savingShowsProgressAndIgnoresASecondSave() = runViewModelTest {
        val port = FakeModelParametersPort().apply { gate = CompletableDeferred() }
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.type("70")
        viewModel.onSave()
        viewModel.onSave()
        viewModel.onCancel()
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.dialog?.saving)
        assertEquals(1, port.calls.size)
        port.gate?.complete(Unit)
        advanceUntilIdle()
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun aFailedSaveKeepsTheDialogAndTheTypedValue() = runViewModelTest {
        val port = FakeModelParametersPort().apply { failure = IllegalStateException("disk") }
        val viewModel = viewModel(port)
        val effects = mutableListOf<ModelParametersEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.type("70")
        viewModel.onSave()
        advanceUntilIdle()
        val dialog = viewModel.state.value.dialog
        assertEquals("70", dialog?.text)
        assertEquals(true, dialog?.saveFailed)
        assertEquals(false, dialog?.saving)
        assertTrue(effects.isEmpty())
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancelClosesTheDialogWithoutAWrite() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Weight, DisplayUnit.MG_DL)
        viewModel.type("70")
        viewModel.onCancel()
        assertNull(viewModel.state.value.dialog)
        assertTrue(port.calls.isEmpty())
    }

    private val emptyingTargets = listOf(
        Triple(ModelDialogTarget.Emptying(EmptyingKind.SOLID_RATE), ModelFieldError.SOLID_RATE_RANGE, "solid"),
        Triple(ModelDialogTarget.Emptying(EmptyingKind.LIQUID_RATE), ModelFieldError.LIQUID_RATE_RANGE, "liquid"),
        Triple(ModelDialogTarget.Emptying(EmptyingKind.SOLID_LAG), ModelFieldError.SOLID_LAG_RANGE, "lag"),
    )

    @Test
    fun emptyingBoundsAreWholeNumbersCheckedBeforeAnyPortCall() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        val refused = listOf(
            emptyingTargets[0] to listOf("29", "401", "0", "-5", "x", "120.5"),
            emptyingTargets[1] to listOf("29", "601", "0", "180,5"),
            emptyingTargets[2] to listOf("-1", "121", "x", "30.5"),
        )
        for ((target, texts) in refused) {
            for (text in texts) {
                viewModel.onOpen(target.first, DisplayUnit.MG_DL)
                viewModel.type(text)
                viewModel.onSave()
                advanceUntilIdle()
                assertEquals(target.second, viewModel.state.value.dialog?.error, "${target.third} $text")
            }
        }
        assertTrue(port.calls.isEmpty())

        val accepted = listOf(
            emptyingTargets[0] to listOf("30" to "solid 30.0", "400" to "solid 400.0"),
            emptyingTargets[1] to listOf("30" to "liquid 30.0", "600" to "liquid 600.0"),
            emptyingTargets[2] to listOf("0" to "lag 0.0", "120" to "lag 120.0"),
        )
        for ((target, cases) in accepted) {
            for ((text, call) in cases) {
                viewModel.onOpen(target.first, DisplayUnit.MG_DL)
                viewModel.type(text)
                viewModel.onSave()
                advanceUntilIdle()
                assertEquals(call, port.calls.last())
                assertNull(viewModel.state.value.dialog)
            }
        }
    }

    @Test
    fun anEmptyEmptyingFieldAndUseDefaultBothClearTheManualValue() = runViewModelTest {
        val port = FakeModelParametersPort()
        val viewModel = viewModel(port)
        for ((target, _, name) in emptyingTargets) {
            viewModel.onOpen(target, DisplayUnit.MG_DL)
            viewModel.type("")
            viewModel.onSave()
            advanceUntilIdle()
            viewModel.onOpen(target, DisplayUnit.MG_DL)
            viewModel.onClearOrUseDefault()
            advanceUntilIdle()
            assertEquals(listOf("$name null", "$name null"), port.calls.takeLast(2))
        }
    }

    @Test
    fun anEmptyingDialogOpensWithTheManualValueOnlyAndAZeroLagIsKept() = runViewModelTest {
        val manual = sampleModel.copy(
            solidRate = CoefficientRow(150.0, 120.0, ModelOrigin.MANUAL),
            solidLag = CoefficientRow(0.0, 30.0, ModelOrigin.MANUAL),
        )
        val viewModel = viewModel(FakeModelParametersPort(manual))
        viewModel.onOpen(ModelDialogTarget.Emptying(EmptyingKind.SOLID_RATE), DisplayUnit.MG_DL)
        assertEquals("150", viewModel.state.value.dialog?.text)
        viewModel.onOpen(ModelDialogTarget.Emptying(EmptyingKind.LIQUID_RATE), DisplayUnit.MG_DL)
        assertEquals("", viewModel.state.value.dialog?.text)
        viewModel.onOpen(ModelDialogTarget.Emptying(EmptyingKind.SOLID_LAG), DisplayUnit.MG_DL)
        assertEquals("0", viewModel.state.value.dialog?.text)
    }

    @Test
    fun aFailedEmptyingSaveIsLoggedOnceAndKeepsTheDialog() = runViewModelTest {
        val port = FakeModelParametersPort().apply { failure = IllegalStateException("disk") }
        val viewModel = viewModel(port)
        viewModel.onOpen(ModelDialogTarget.Emptying(EmptyingKind.SOLID_RATE), DisplayUnit.MG_DL)
        viewModel.type("150")
        viewModel.onSave()
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.dialog?.saveFailed)
        assertEquals("150", viewModel.state.value.dialog?.text)
        assertEquals(1, logger.records.size)
    }
}
