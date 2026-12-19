package com.ddiary.app.full

import com.ddiary.calibration.DirectCgmPipeline
import com.ddiary.calibration.DirectSensorStore
import com.ddiary.calibration.IdentityCalibrationLens
import com.ddiary.calibration.RevisionSource
import com.ddiary.calibration.SlotCalibration
import com.ddiary.cgmdirect.DirectCgmEvent
import com.ddiary.cgmdirect.Oop2Pin
import com.ddiary.cgmdirect.RefusalReason
import com.ddiary.cgmdirect.SensorFamily
import com.ddiary.cgmdirect.SensorState
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.ui.full.cgm.DirectCgmError
import com.ddiary.ui.full.cgm.Oop2Status
import com.ddiary.ui.full.cgm.ScanOutcome
import com.ddiary.ui.full.cgm.SensorPill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class LiveDirectCgmSensorPortTest {
    private class FakeReader : SensorReader<String> {
        var events: List<DirectCgmEvent> = emptyList()
        var refusal: RefusalReason? = null
        val enabled = mutableListOf<String>()

        override fun read(tag: String): List<DirectCgmEvent> = events

        override fun enableStreaming(tag: String): RefusalReason? {
            enabled += tag
            return refusal
        }
    }

    private class FakeStreamHost : StreamHost {
        val calls = mutableListOf<String>()

        override fun resume() {
            calls += "resume"
        }

        override fun stop() {
            calls += "stop"
        }
    }

    private val clock = CgmTestClock()
    private val logger = CgmTestLogger()
    private val log = cgmLog(clock, logger)
    private val sessions = FakeSessions()
    private val readings = FakeReadings()
    private val transport = FakeTransportStore()
    private val reader = FakeReader()
    private val host = FakeStreamHost()
    private val signature = FakeOop2Signature()
    private var bluetooth = true
    private val serial = testSerial()
    private val captureMs = clock.nowMs

    private val pipeline = DirectCgmPipeline(
        store = DirectSensorStore(sessions, readings),
        entries = GlucoseEntryService(AppShellFakeGlucoseRepository(), clock, CgmTestIds(), logger),
        calibration = SlotCalibration(IdentityCalibrationLens, RevisionSource(clock)),
        clock = clock,
        idGenerator = CgmTestIds(),
        logger = logger,
    )
    private val pipe = DirectCgmEventPipe(pipeline, sessions, ZeroOffsets, log)
    private val port = LiveDirectCgmSensorPort(
        parts = CgmPortParts(
            reader = reader,
            oop2 = Oop2Pin(signature, FakeOop2PinStore(), log),
            transport = transport,
            store = DirectSensorStore(sessions, readings),
            events = pipe,
            stream = host,
        ),
        env = CgmPortEnvironment(clock, ZeroOffsets, log, { bluetooth }, Dispatchers.Unconfined),
    )

    private fun scanned(age: Int = 600, state: SensorState = SensorState.Active) =
        DirectCgmEvent.SensorScanned(serial, SensorFamily.Libre2, state, age, captureMs)

    private fun backfill(vararg minutes: Int) = DirectCgmEvent.Backfill(
        serial,
        minutes.map { DirectCgmEvent.MinuteReading(serial, it, captureMs - (600 - it) * 60_000L, 110.0 + it) },
    )

    private fun scan(tag: String = "tag"): ScanOutcome = runBlocking {
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { port.scan {} }
        port.onTag(tag)
        withTimeout(5_000) { waiting.await() }
    }

    private fun confirm() {
        transport.stored = testTransport()
    }

    @Test
    fun aScanOfAConfirmedSensorStoresItsMinutesAndCountsTheHistoryPoints() {
        confirm()
        reader.events = listOf(scanned(), backfill(585, 599, 600))

        assertEquals(ScanOutcome.Done(3), scan())

        assertEquals(setOf(585, 599, 600), readings.stored.keys.map { it.second }.toSet())
        assertEquals(serial.value, sessions.observeCurrentValue()?.serial)
        assertEquals("Active", sessions.observeCurrentValue()?.state)
    }

    @Test
    fun theNewestSixteenMinutesOfABackfillAreTheTrendAndTheOlderOnesTheHistory() {
        confirm()
        reader.events = listOf(scanned(), backfill(570, 584, 585, 600))

        scan()

        val origins = readings.origins()
        assertEquals(ReadingOrigin.NFC_HISTORY, origins[570])
        assertEquals(ReadingOrigin.NFC_HISTORY, origins[584])
        assertEquals(ReadingOrigin.NFC_TREND, origins[585])
        assertEquals(ReadingOrigin.NFC_TREND, origins[600])
    }

    @Test
    fun aScanOfANewSerialAsksForTheTakeoverAndWritesNothing() {
        reader.events = listOf(scanned(), backfill(600))

        assertEquals(ScanOutcome.NeedsTakeover(serial.value), scan())

        assertTrue(readings.stored.isEmpty())
        assertNull(sessions.observeCurrentValue())
        assertTrue(reader.enabled.isEmpty())
    }

    @Test
    fun theTakeoverEnablesStreamingOnTheScannedTagThenStoresTheScanAndStartsTheSession() {
        reader.events = listOf(scanned(), backfill(599, 600))
        scan("held-tag")

        val outcome = runBlocking { port.takeOver(serial.value) }

        assertEquals(ScanOutcome.Done(2), outcome)
        assertEquals(listOf("held-tag"), reader.enabled)
        assertEquals(setOf(599, 600), readings.stored.keys.map { it.second }.toSet())
        assertEquals(listOf("resume"), host.calls)
    }

    @Test
    fun aRefusedTakeoverStoresNothingAndStartsNothing() {
        reader.events = listOf(scanned(), backfill(600))
        scan()
        reader.refusal = RefusalReason.TagReadFailed

        val outcome = runBlocking { port.takeOver(serial.value) }

        assertEquals(ScanOutcome.Failed(DirectCgmError.ScanFailed), outcome)
        assertTrue(readings.stored.isEmpty())
        assertTrue(host.calls.isEmpty())
    }

    @Test
    fun aTakeoverForASerialThatWasNotScannedFails() {
        val outcome = runBlocking { port.takeOver("0OTHER") }

        assertEquals(ScanOutcome.Failed(DirectCgmError.ScanFailed), outcome)
        assertTrue(reader.enabled.isEmpty())
    }

    @Test
    fun refusalsMapToTheScreensErrors() {
        val expected = mapOf(
            RefusalReason.Oop2Unavailable to DirectCgmError.Oop2NotInstalled,
            RefusalReason.Timeout to DirectCgmError.Oop2Timeout,
            RefusalReason.Oop2Refused to DirectCgmError.Oop2Timeout,
            RefusalReason.Busy to DirectCgmError.Oop2Timeout,
            RefusalReason.UnsupportedSensor to DirectCgmError.Unsupported,
            RefusalReason.SensorFailed to DirectCgmError.Unsupported,
            RefusalReason.NotStarted to DirectCgmError.NotStarted,
            RefusalReason.TagReadFailed to DirectCgmError.ScanFailed,
            RefusalReason.CorruptImage to DirectCgmError.ScanFailed,
            RefusalReason.StorageFailed to DirectCgmError.ScanFailed,
            RefusalReason.Oop2SignatureChanged to DirectCgmError.ScanFailed,
        )
        assertEquals(RefusalReason.entries.toSet(), expected.keys)
        expected.forEach { (reason, error) ->
            clock.nowMs += 10_000
            reader.events = listOf(scanned(), DirectCgmEvent.Refused(reason))

            assertEquals(ScanOutcome.Failed(error), scan(), reason.name)
        }
        assertTrue(readings.stored.isEmpty())
        assertNull(sessions.observeCurrentValue())
    }

    @Test
    fun aTagWithNoSensorConfirmedAsksToOpenTheScreenAndTheNextScanReadsIt() {
        reader.events = listOf(scanned(), backfill(600))
        port.onTag("tapped")

        runBlocking { withTimeout(5_000) { port.openRequests.first() } }
        val outcome = runBlocking { withTimeout(5_000) { port.scan {} } }

        assertEquals(ScanOutcome.NeedsTakeover(serial.value), outcome)
    }

    @Test
    fun aTagWithAConfirmedSensorAndNoScanWaitingIsIgnored() {
        confirm()
        port.onTag("tapped")

        val opened = runBlocking { kotlinx.coroutines.withTimeoutOrNull(200) { port.openRequests.first() } }

        assertNull(opened)
    }

    @Test
    fun releaseStopsTheSessionClearsTheTransportAndEndsTheSensorSession() {
        confirm()
        reader.events = listOf(scanned(), backfill(600))
        scan()

        runBlocking { port.release() }

        assertEquals(listOf("stop"), host.calls)
        assertNull(transport.stored)
        assertEquals(listOf(serial.value), sessions.ended)
        assertNull(runBlocking { port.model.first() }.sensor)
    }

    @Test
    fun theModelShowsAStreamingSensorWithItsAgesAndTheLastScan() {
        confirm()
        reader.events = listOf(scanned(age = 600), backfill(599, 600))
        scan()

        val model = runBlocking { port.model.first() }

        val sensor = assertNotNull(model.sensor)
        assertEquals(serial.value, sensor.serial)
        assertEquals(SensorPill.Streaming(0), sensor.pill)
        assertEquals(600, sensor.runningMinutes)
        assertEquals(14 * 24 * 60 - 600, sensor.timeLeftMinutes)
        assertEquals(2, sensor.lastScan?.historyPoints)
        assertEquals(Oop2Status.Pinned, model.oop2)
        assertFalse(model.bluetoothPermissionNeeded)
    }

    @Test
    fun theModelShowsWarmUpNoPacketsAndEndedPills() {
        confirm()
        reader.events = listOf(scanned(age = 20), backfill(20))
        scan()
        assertEquals(SensorPill.WarmUp(40), runBlocking { port.model.first() }.sensor?.pill)

        sessions.resetFor(serial.value)
        reader.events = listOf(scanned(age = 600), backfill(600))
        scan()
        clock.nowMs += 12 * 60_000L
        assertEquals(SensorPill.NoPackets(12), runBlocking { port.model.first() }.sensor?.pill)

        reader.events = listOf(scanned(age = 612, state = SensorState.Expired))
        clock.nowMs += 10_000
        scan()
        assertEquals(SensorPill.Ended, runBlocking { port.model.first() }.sensor?.pill)
    }

    @Test
    fun theModelReportsOop2AndBluetoothState() {
        signature.digest = null
        bluetooth = false

        val missing = runBlocking { port.model.first() }
        assertEquals(Oop2Status.NotInstalled, missing.oop2)
        assertTrue(missing.bluetoothPermissionNeeded)
        assertNull(missing.sensor)

        signature.digest = "aa"
        assertEquals(Oop2Status.Pinned, runBlocking { port.model.first() }.oop2)
        signature.digest = "bb"
        assertEquals(Oop2Status.SignatureChanged, runBlocking { port.model.first() }.oop2)

        runBlocking { port.trustNewOop2Signature() }
        assertEquals(Oop2Status.Pinned, runBlocking { port.model.first() }.oop2)
    }

    @Test
    fun afterTheBluetoothPermissionResultTheSessionIsStartedAgain() {
        port.onBluetoothPermissionResult()

        assertEquals(listOf("resume"), host.calls)
    }
}
