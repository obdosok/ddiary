package com.ddiary.calibration

import com.ddiary.common.Severity
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class DirectCgmPipelineTest {
    private val clock = FakeClock(epochMs = NOW)
    private val sessions = FakeSessionRepository()
    private val readings = FakeReadingRepository()
    private val glucose = FakeGlucoseRepository()
    private val logger = FakeLogger()
    private val ids = SequentialIdGenerator()
    private val entries = GlucoseEntryService(glucose, clock, ids, logger)

    private fun pipeline(lens: CalibrationLens = IdentityCalibrationLens) =
        DirectCgmPipeline(
            DirectSensorStore(sessions, readings),
            entries,
            SlotCalibration(lens, RevisionSource(clock)),
            clock,
            ids,
            logger,
        )

    private fun minute(
        sensorMinute: Int,
        mgDl: Double = 120.0,
        origin: ReadingOrigin = ReadingOrigin.BLE,
        serial: String = SERIAL,
    ) = DirectMinute(serial, sensorMinute, EventTime(START + sensorMinute * MINUTE_MS, OFFSET), mgDl, origin)

    private fun level(sensorMinute: Int) = glucose.rows[SourceId.CGM_DIRECT to "libre2:$SERIAL:$sensorMinute"]

    @Test
    fun aMinuteDivisibleByFiveReachesLevelAWithProvenanceTimeAndOffset() = runTest {
        pipeline().onMinutes(listOf(minute(10, 126.0)))

        val row = checkNotNull(level(10))
        assertEquals(126.0, row.value.mgDl)
        assertEquals(SourceId.CGM_DIRECT, row.source)
        assertEquals(EventTime(START + 10 * MINUTE_MS, OFFSET), row.eventTime)
        assertEquals(GlucosePlausibilityStatus.OK, row.status)
        assertEquals(NOW, row.sourceRevision)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun theValueReachesLevelAUnrounded() = runTest {
        pipeline().onMinutes(listOf(minute(5, 123.456789)))

        assertEquals(123.456789, checkNotNull(level(5)).value.mgDl)
        assertEquals(123.456789, readings.stored.getValue(SERIAL).getValue(5).factoryMgDl)
    }

    @Test
    fun minutesNotDivisibleByFiveStayInDataFOnly() = runTest {
        pipeline().onMinutes(listOf(minute(1), minute(2), minute(3), minute(4), minute(6)))

        assertEquals(5, readings.stored.getValue(SERIAL).size)
        assertEquals(0, glucose.importCalls)
        assertTrue(glucose.rows.isEmpty())
    }

    @Test
    fun aBatchStoresEveryMinuteAndImportsOnlyTheSlots() = runTest {
        pipeline().onMinutes((0..10).map { minute(it) })

        assertEquals(11, readings.stored.getValue(SERIAL).size)
        val ids = glucose.rows.keys.map { it.second }.toSet()
        assertEquals(setOf("libre2:$SERIAL:0", "libre2:$SERIAL:5", "libre2:$SERIAL:10"), ids)
        assertEquals(1, glucose.importCalls)
    }

    @Test
    fun bleNfcTrendAndNfcHistoryOfOneSlotGiveOneLevelARecord() = runTest {
        val pipeline = pipeline()

        pipeline.onMinutes(listOf(minute(15, 100.0, ReadingOrigin.NFC_HISTORY)))
        clock.epochMs += 1
        pipeline.onMinutes(listOf(minute(15, 101.0, ReadingOrigin.NFC_TREND)))
        clock.epochMs += 1
        pipeline.onMinutes(listOf(minute(15, 102.0, ReadingOrigin.BLE)))
        clock.epochMs += 1
        pipeline.onMinutes(listOf(minute(15, 103.0, ReadingOrigin.NFC_HISTORY)))

        assertEquals(1, glucose.rows.size)
        assertEquals(1, readings.stored.getValue(SERIAL).size)
        assertEquals(102.0, checkNotNull(level(15)).value.mgDl)
    }

    @Test
    fun aLaterImportOfTheSameSlotCarriesAHigherRevision() = runTest {
        val pipeline = pipeline()
        pipeline.onMinutes(listOf(minute(20, 100.0, ReadingOrigin.NFC_HISTORY)))
        val first = checkNotNull(level(20)).sourceRevision

        clock.epochMs += 60_000
        pipeline.onMinutes(listOf(minute(20, 110.0, ReadingOrigin.BLE)))

        assertEquals(110.0, checkNotNull(level(20)).value.mgDl)
        assertTrue(checkNotNull(level(20)).sourceRevision!! > first!!)
    }

    @Test
    fun anImplausibleValueIsStoredAsImplausibleThroughTheEntryService() = runTest {
        pipeline().onMinutes(listOf(minute(25, 900.0), minute(30, 10.0)))

        assertEquals(GlucosePlausibilityStatus.IMPLAUSIBLE, checkNotNull(level(25)).status)
        assertEquals(GlucosePlausibilityStatus.IMPLAUSIBLE, checkNotNull(level(30)).status)
        assertEquals(900.0, readings.stored.getValue(SERIAL).getValue(25).factoryMgDl)
    }

    @Test
    fun theLensChangesTheShownValueButNotTheStoredFactoryValue() = runTest {
        pipeline { factory, _, _ -> factory + 7.5 }.onMinutes(listOf(minute(35, 100.0)))

        assertEquals(107.5, checkNotNull(level(35)).value.mgDl)
        assertEquals(100.0, readings.stored.getValue(SERIAL).getValue(35).factoryMgDl)
    }

    @Test
    fun aNewSerialStartsANewSessionAndEndsTheOpenOne() = runTest {
        val pipeline = pipeline()
        val start = EventTime(START, OFFSET)

        pipeline.onSessionStarted(DirectSessionStart("AAA", "libre2", start))
        pipeline.onSessionStarted(DirectSessionStart("AAA", "libre2", start))
        pipeline.onSessionStarted(DirectSessionStart("BBB", "libre2", EventTime(START + MINUTE_MS, OFFSET)))

        assertEquals(listOf("AAA", "BBB"), sessions.sessions.map { it.serial })
        assertEquals(START + MINUTE_MS, sessions.sessions[0].endedAtMs)
        assertNull(sessions.sessions[1].endedAtMs)
    }

    @Test
    fun aSessionStoreFailureIsLoggedOnceWithoutValues() = runTest {
        val cause = IllegalStateException(SERIAL)
        sessions.failure = LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE, cause)

        pipeline().onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))

        val record = logger.records.single()
        assertEquals("calibration.session_store_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
    }

    @Test
    fun aDataFWriteFailureIsLoggedOnceSkipsTheImportAndTheNextMinuteFlows() = runTest {
        val pipeline = pipeline()
        readings.failure = LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE)

        pipeline.onMinutes(listOf(minute(40, 111.0)))

        assertEquals("calibration.reading_store_failed", logger.records.single().eventCode.value)
        assertEquals(0, glucose.importCalls)

        readings.failure = null
        pipeline.onMinutes(listOf(minute(45, 112.0)))

        assertEquals(112.0, checkNotNull(level(45)).value.mgDl)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun anUnknownSessionIsLoggedOnceAndNothingReachesLevelA() = runTest {
        readings.failure = LevelFStorageException(LevelFStorageException.Reason.UNKNOWN_SESSION)

        pipeline().onMinutes(listOf(minute(50), minute(55)))

        assertEquals(1, logger.records.size)
        assertTrue(glucose.rows.isEmpty())
    }

    @Test
    fun aReadBackFailureIsLoggedOnce() = runTest {
        readings.readFailure = LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE)

        pipeline().onMinutes(listOf(minute(60), minute(65)))

        assertEquals("calibration.reading_store_failed", logger.records.single().eventCode.value)
        assertEquals(0, glucose.importCalls)
    }

    @Test
    fun anEntryServiceFailureIsLoggedOnceByTheServiceAndTheNextMinuteFlows() = runTest {
        val pipeline = pipeline()
        glucose.failure = IllegalStateException("disk")

        pipeline.onMinutes(listOf(minute(70, 111.0)))

        assertEquals("diary.glucose_write_failed", logger.records.single().eventCode.value)
        assertEquals(1, readings.stored.getValue(SERIAL).size)

        glucose.failure = null
        pipeline.onMinutes(listOf(minute(75, 112.0)))

        assertEquals(112.0, checkNotNull(level(75)).value.mgDl)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun cancellationIsRethrownAndNeverLogged() = runTest {
        readings.failure = CancellationException("stop")
        assertFailsWith<CancellationException> { pipeline().onMinutes(listOf(minute(90))) }

        readings.failure = null
        glucose.failure = CancellationException("stop")
        assertFailsWith<CancellationException> { pipeline().onMinutes(listOf(minute(95))) }

        sessions.failure = CancellationException("stop")
        assertFailsWith<CancellationException> {
            pipeline().onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))
        }

        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun readingsOfDifferentSerialsStayApart() = runTest {
        pipeline().onMinutes(listOf(minute(100, 100.0, serial = "AAA"), minute(100, 120.0, serial = "BBB")))

        assertEquals(100.0, checkNotNull(glucose.rows[SourceId.CGM_DIRECT to "libre2:AAA:100"]).value.mgDl)
        assertEquals(120.0, checkNotNull(glucose.rows[SourceId.CGM_DIRECT to "libre2:BBB:100"]).value.mgDl)
    }

    private companion object {
        const val SERIAL = "0M0012345"
        const val START = 1_700_000_000_000L
        const val NOW = START + 1_000 * 60_000L
        const val MINUTE_MS = 60_000L
        const val OFFSET = 7_200
    }
}
