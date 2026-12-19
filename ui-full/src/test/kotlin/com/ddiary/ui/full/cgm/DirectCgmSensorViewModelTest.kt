package com.ddiary.ui.full.cgm

import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class DirectCgmSensorViewModelTest {
    private val confirmed = DirectCgmModel(oop2 = Oop2Status.Pinned, sensor = card())

    @Test
    fun mirrorsTheLiveModelOfThePort() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed)
        val viewModel = viewModel(port)
        advanceUntilIdle()
        assertEquals(confirmed, viewModel.state.value.model)

        val next = confirmed.copy(sensor = card(SensorPill.WarmUp(42)))
        port.emit(next)
        advanceUntilIdle()
        assertEquals(next, viewModel.state.value.model)
    }

    @Test
    fun rescanOfAConfirmedSerialShowsNoDialogAndReportsTheHistoryPoints() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed).apply { scanOutcome = ScanOutcome.Done(37) }
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(1, port.scans)
        assertTrue(port.takeOvers.isEmpty())
        assertNull(viewModel.state.value.dialog)
        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
        assertEquals(listOf(BackfillDone(37)), effects)
    }

    @Test
    fun scanShowsHoldThePhoneThenReadingOnceTheTagIsRead() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed).apply {
            tagGate = CompletableDeferred()
            readGate = CompletableDeferred()
        }
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        runCurrent()
        assertEquals(ScanProgress.HoldPhone, viewModel.state.value.scan)

        port.tagGate?.complete(Unit)
        runCurrent()
        assertEquals(ScanProgress.Reading, viewModel.state.value.scan)

        port.readGate?.complete(Unit)
        runCurrent()
        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
    }

    @Test
    fun holdThePhoneHintEndsAfterThirtySecondsWithoutAnError() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed).apply { tagGate = CompletableDeferred() }
        val viewModel = viewModel(port)
        advanceUntilIdle()
        viewModel.onScanAgain()
        advanceTimeBy(29_000)
        assertEquals(ScanProgress.HoldPhone, viewModel.state.value.scan)

        advanceTimeBy(1_500)
        advanceUntilIdle()

        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
        assertNull(viewModel.state.value.error)
        viewModel.onScanAgain()
        advanceUntilIdle()
        assertEquals(2, port.scans)
    }

    @Test
    fun firstScanOfASerialAsksForTheTakeoverAndDoesNotEnableStreaming() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.Pinned))
            .apply { scanOutcome = ScanOutcome.NeedsTakeover("SERIAL1") }
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(DirectCgmDialog.TakeOver("SERIAL1"), viewModel.state.value.dialog)
        assertTrue(port.takeOvers.isEmpty())
        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
    }

    @Test
    fun confirmingTheTakeoverEnablesStreamingForThatSerialOnly() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.Pinned)).apply {
            scanOutcome = ScanOutcome.NeedsTakeover("SERIAL1")
            takeOverOutcome = ScanOutcome.Done(12)
        }
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()
        viewModel.onScanAgain()
        advanceUntilIdle()

        viewModel.onTakeOverConfirm()
        advanceUntilIdle()

        assertEquals(listOf("SERIAL1"), port.takeOvers)
        assertNull(viewModel.state.value.dialog)
        assertEquals(listOf(BackfillDone(12)), effects)
    }

    @Test
    fun cancellingTheTakeoverNeverEnablesStreaming() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.Pinned))
            .apply { scanOutcome = ScanOutcome.NeedsTakeover("SERIAL1") }
        val viewModel = viewModel(port)
        advanceUntilIdle()
        viewModel.onScanAgain()
        advanceUntilIdle()

        viewModel.onDialogDismissed()
        advanceUntilIdle()

        assertNull(viewModel.state.value.dialog)
        assertTrue(port.takeOvers.isEmpty())
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun takeoverConfirmWithoutAnOpenTakeoverDialogIsIgnored() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed)
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onTakeOverConfirm()
        advanceUntilIdle()

        assertTrue(port.takeOvers.isEmpty())
    }

    @Test
    fun scanErrorsKeepTheLastGoodCardAndClearOnTheNextScan() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed)
            .apply { scanOutcome = ScanOutcome.Failed(DirectCgmError.Oop2Timeout) }
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()
        assertEquals(DirectCgmError.Oop2Timeout, viewModel.state.value.error)
        assertEquals(confirmed.sensor, viewModel.state.value.model.sensor)

        port.scanOutcome = ScanOutcome.Done(0)
        viewModel.onScanAgain()
        advanceUntilIdle()
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun aFailedTakeoverShowsItsErrorWithoutAnyHistoryEffect() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.Pinned)).apply {
            scanOutcome = ScanOutcome.NeedsTakeover("SERIAL1")
            takeOverOutcome = ScanOutcome.Failed(DirectCgmError.ScanFailed)
        }
        val viewModel = viewModel(port)
        val effects = collectEffects(viewModel)
        advanceUntilIdle()
        viewModel.onScanAgain()
        advanceUntilIdle()
        viewModel.onTakeOverConfirm()
        advanceUntilIdle()

        assertEquals(DirectCgmError.ScanFailed, viewModel.state.value.error)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun missingOop2BlocksTheScanWithItsError() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.NotInstalled))
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(0, port.scans)
        assertEquals(DirectCgmError.Oop2NotInstalled, viewModel.state.value.error)
        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
    }

    @Test
    fun changedSignatureOpensItsDialogInsteadOfScanning() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.SignatureChanged))
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(0, port.scans)
        assertEquals(DirectCgmDialog.Oop2SignatureChanged, viewModel.state.value.dialog)
    }

    @Test
    fun trustingTheNewSignatureCallsThePortOnlyFromItsOwnDialog() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(DirectCgmModel(oop2 = Oop2Status.SignatureChanged))
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onTrustOop2()
        advanceUntilIdle()
        assertEquals(0, port.trusts)

        viewModel.onReviewOop2()
        assertEquals(DirectCgmDialog.Oop2SignatureChanged, viewModel.state.value.dialog)
        viewModel.onDialogDismissed()
        assertEquals(0, port.trusts)

        viewModel.onReviewOop2()
        viewModel.onTrustOop2()
        advanceUntilIdle()
        assertEquals(1, port.trusts)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun releaseNeedsItsConfirmation() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed)
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onReleaseClick()
        assertEquals(DirectCgmDialog.Release, viewModel.state.value.dialog)
        viewModel.onDialogDismissed()
        advanceUntilIdle()
        assertEquals(0, port.releases)

        viewModel.onReleaseClick()
        viewModel.onReleaseConfirm()
        advanceUntilIdle()
        assertEquals(1, port.releases)
        assertNull(viewModel.state.value.dialog)
    }

    @Test
    fun aThrowingScanBecomesTheScanFailedErrorAndIsLoggedWithoutDetails() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed)
            .apply { scanFailure = IllegalStateException("tag SERIAL1 buffer") }
        val logger = RecordingLogger()
        val viewModel = viewModel(port, logger)
        advanceUntilIdle()

        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(DirectCgmError.ScanFailed, viewModel.state.value.error)
        assertEquals(ScanProgress.Idle, viewModel.state.value.scan)
        assertEquals(1, logger.records.size)
        assertEquals("ui.cgm_direct_scan_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun aSecondScanWhileOneRunsIsIgnored() = runViewModelTest {
        val port = FakeDirectCgmSensorPort(confirmed).apply { tagGate = CompletableDeferred() }
        val viewModel = viewModel(port)
        advanceUntilIdle()

        viewModel.onScanAgain()
        viewModel.onScanAgain()
        advanceUntilIdle()

        assertEquals(1, port.scans)
    }

    private fun TestScope.viewModel(
        port: FakeDirectCgmSensorPort,
        logger: RecordingLogger = RecordingLogger(),
    ) = DirectCgmSensorViewModel(
        port = port,
        idGenerator = SequentialIdGenerator(),
        clock = FixedClock(1_700_000_000_000L),
        logger = logger,
    )

    private fun TestScope.collectEffects(viewModel: DirectCgmSensorViewModel): List<BackfillDone> {
        val effects = mutableListOf<BackfillDone>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        return effects
    }

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
