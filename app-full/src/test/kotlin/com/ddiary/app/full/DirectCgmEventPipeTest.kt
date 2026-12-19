package com.ddiary.app.full

import com.ddiary.calibration.DirectCgmPipeline
import com.ddiary.calibration.DirectSensorStore
import com.ddiary.calibration.IdentityCalibrationLens
import com.ddiary.calibration.RevisionSource
import com.ddiary.calibration.SlotCalibration
import com.ddiary.cgmdirect.DirectCgmEvent
import com.ddiary.cgmdirect.LinkStatus
import com.ddiary.cgmdirect.SensorFamily
import com.ddiary.cgmdirect.SensorState
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.diary.GlucoseEntryService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class DirectCgmEventPipeTest {
    private val clock = CgmTestClock()
    private val logger = CgmTestLogger()
    private val sessions = FakeSessions()
    private val readings = FakeReadings()
    private val serial = testSerial()
    private val pipe = DirectCgmEventPipe(
        pipeline = DirectCgmPipeline(
            store = DirectSensorStore(sessions, readings),
            entries = GlucoseEntryService(AppShellFakeGlucoseRepository(), clock, CgmTestIds(), logger),
            calibration = SlotCalibration(IdentityCalibrationLens, RevisionSource(clock)),
            clock = clock,
            idGenerator = CgmTestIds(),
            logger = logger,
        ),
        sessions = sessions,
        offsets = ZeroOffsets,
        log = cgmLog(clock, logger),
    )

    @Test
    fun aScanOpensTheSessionAtTheSensorStartAndRecordsItsState() {
        val capture = clock.nowMs
        runBlocking {
            pipe.handle(
                listOf(DirectCgmEvent.SensorScanned(serial, SensorFamily.Libre2Plus, SensorState.WarmUp, 30, capture)),
            )
        }

        val session = sessions.observeCurrentValue()
        assertEquals(capture - 30 * 60_000L, session?.startedAt?.utcEpochMs)
        assertEquals("libre2plus", session?.family)
        assertEquals("WarmUp", session?.state)
    }

    @Test
    fun aLiveMinuteIsStoredWithTheBleOriginAndALinkStateIsKept() {
        val capture = clock.nowMs
        runBlocking {
            pipe.handle(
                listOf(DirectCgmEvent.SensorScanned(serial, SensorFamily.Libre2, SensorState.Active, 600, capture)),
            )
            pipe.handle(
                listOf(
                    DirectCgmEvent.MinuteReading(serial, 601, capture + 60_000L, 123.4),
                    DirectCgmEvent.LinkState(serial, LinkStatus.Streaming, capture + 60_000L),
                ),
            )
        }

        assertEquals(ReadingOrigin.BLE, readings.origins()[601])
        assertEquals(123.4, readings.stored.getValue(serial.value to 601).factoryMgDl)
        assertEquals(LinkStatus.Streaming, pipe.link.value?.status)
        assertEquals(capture + 60_000L, pipe.link.value?.lastPacketTimeUtcMs)
    }

    @Test
    fun forgettingTheLinkClearsItAndARefusalChangesNothing() {
        runBlocking {
            pipe.handle(listOf(DirectCgmEvent.LinkState(serial, LinkStatus.Lost, null)))
            pipe.forgetLink()
            pipe.handle(listOf(DirectCgmEvent.Refused(com.ddiary.cgmdirect.RefusalReason.Timeout)))
        }

        assertNull(pipe.link.value)
        assertNull(sessions.observeCurrentValue())
    }
}
