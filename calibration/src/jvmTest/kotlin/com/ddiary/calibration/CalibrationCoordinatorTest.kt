package com.ddiary.calibration

import com.ddiary.common.Clock
import com.ddiary.common.Severity
import com.ddiary.dataf.CheckVerdict
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class CalibrationCoordinatorTest {
    private val clock = FakeClock(epochMs = at(200))
    private val sessions = FakeSessionRepository()
    private val readings = FakeReadingRepository()
    private val glucose = FakeGlucoseRepository()
    private val logger = FakeLogger()
    private val ids = SequentialIdGenerator()
    private val checks = FakeCheckRepository()
    private val fingersticks = FakeFingersticks()
    private val setting = FakeSetting()
    private val entries = GlucoseEntryService(glucose, clock, ids, logger)
    private val store = DirectSensorStore(sessions, readings)
    private val ports = CalibrationPorts(store, checks, fingersticks, setting)
    private val coordinator = CalibrationCoordinator(ports, entries, clock, ids, logger)
    private val pipeline =
        DirectCgmPipeline(store, entries, coordinator.calibration, clock, ids, logger)

    private fun at(minute: Int) = START + minute * MINUTE_MS

    private fun minute(sensorMinute: Int, mgDl: Double, serial: String = SERIAL) =
        DirectMinute(serial, sensorMinute, EventTime(at(sensorMinute), OFFSET), mgDl, ReadingOrigin.BLE)

    private fun level(sensorMinute: Int, serial: String = SERIAL) =
        glucose.rows[SourceId.CGM_DIRECT to "libre2:$serial:$sensorMinute"]

    private fun shown(sensorMinute: Int, serial: String = SERIAL) = checkNotNull(level(sensorMinute, serial)).value.mgDl

    private fun fingerstick(id: String, minute: Int, mgDl: Double) = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(at(minute), OFFSET),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0L,
    )

    private suspend fun seedFlat(count: Int = 201, mgDl: Double = 120.0) {
        pipeline.onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))
        pipeline.onMinutes((0 until count).map { minute(it, mgDl) })
        clock.epochMs += 1_000
        coordinator.reconcile()
        clock.epochMs += 1_000
    }

    private fun restartedCoordinator() = CalibrationCoordinator(ports, entries, clock, ids, logger)

    private fun forward(offset: Double, minutes: Int) = 120.0 + offset * 0.5.pow(minutes / 60.0 / 12.0)

    @Test
    fun aUsedCheckCorrectsTheNextSlotsAndTheTwoHoursBeforeIt() = runTest {
        seedFlat()
        val originalRevision = checkNotNull(level(0)).sourceRevision!!
        fingersticks.put(fingerstick("f1", 120, 110.0))

        coordinator.reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
        assertEquals(forward(-10.0, 5), shown(125), TOLERANCE)
        assertEquals(115.0, shown(60), TOLERANCE)
        assertEquals(120.0, shown(0), TOLERANCE)
        assertEquals(originalRevision, checkNotNull(level(0)).sourceRevision!!)
        assertTrue(checkNotNull(level(120)).sourceRevision!! > originalRevision)
        val row = checkNotNull(checks.row("f1"))
        assertEquals(CheckVerdict.USED, row.verdict)
        assertEquals(MeterOffsetMethod.VERSION, row.methodVersion)
        assertEquals(-10.0, checkNotNull(row.offsetMgDl), TOLERANCE)
        assertEquals("s-1", row.sessionId)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun theLensCorrectsSlotsThePipelineImportsLater() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()

        clock.epochMs = at(220)
        pipeline.onMinutes(listOf(minute(205, 120.0)))

        assertEquals(forward(-10.0, 85), shown(205), TOLERANCE)
    }

    @Test
    fun excludingTheCheckKeepsItStoredAndRestoresTheEarlierValues() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        val corrected = checkNotNull(level(120)).sourceRevision!!
        clock.epochMs += 1_000

        checks.setExcluded("f1", true)
        coordinator.reconcile()

        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(120.0, shown(60), TOLERANCE)
        assertEquals(120.0, shown(125), TOLERANCE)
        assertTrue(checkNotNull(level(120)).sourceRevision!! > corrected)
        val row = checkNotNull(checks.row("f1"))
        assertEquals(CheckVerdict.USED, row.verdict)
        assertTrue(row.excluded)
    }

    @Test
    fun includingTheCheckAgainGivesTheSameValuesWithAHigherRevision() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        val firstValues = (0..200 step 5).associateWith { shown(it) }
        val firstRevision = checkNotNull(level(120)).sourceRevision!!
        clock.epochMs += 1_000
        checks.setExcluded("f1", true)
        coordinator.reconcile()
        val excludedRevision = checkNotNull(level(120)).sourceRevision!!
        clock.epochMs += 1_000

        checks.setExcluded("f1", false)
        coordinator.reconcile()

        assertEquals(firstValues, (0..200 step 5).associateWith { shown(it) })
        assertTrue(checkNotNull(level(120)).sourceRevision!! > excludedRevision)
        assertTrue(excludedRevision > firstRevision)
        assertEquals(201, glucose.rows.size)
    }

    @Test
    fun aReconcileWithNothingNewWritesNothing() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        val calls = glucose.importCalls
        val upserts = checks.upserts

        coordinator.reconcile()
        coordinator.reconcile()

        assertEquals(calls, glucose.importCalls)
        assertEquals(upserts, checks.upserts)
    }

    @Test
    fun aFastChangeCheckIsStoredAndChangesNothing() = runTest {
        pipeline.onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))
        pipeline.onMinutes((0..200).map { minute(it, 60.0 + it * 2.0) })
        clock.epochMs += 1_000
        coordinator.reconcile()
        clock.epochMs += 1_000
        val calls = glucose.importCalls
        fingersticks.put(fingerstick("f1", 120, 250.0))

        coordinator.reconcile()

        val row = checkNotNull(checks.row("f1"))
        assertEquals(CheckVerdict.FAST_CHANGE, row.verdict)
        assertEquals(300.0, checkNotNull(row.factoryMgDl), TOLERANCE)
        assertEquals(2.0, checkNotNull(row.rateMgDlPerMin), TOLERANCE)
        assertNull(row.offsetMgDl)
        assertEquals(calls, glucose.importCalls)
        assertEquals(300.0, shown(120), TOLERANCE)
    }

    @Test
    fun aCheckIsPendingUntilFifteenMinutesPassThenItIsEvaluated() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 190, 110.0))

        val due = coordinator.reconcile()

        assertEquals(CheckVerdict.PENDING, checkNotNull(checks.row("f1")).verdict)
        assertEquals(at(205), due)
        assertEquals(120.0, shown(190), TOLERANCE)
        pipeline.onMinutes((201..210).map { minute(it, 120.0) })
        clock.epochMs = at(205)

        assertNull(coordinator.reconcile())

        assertEquals(CheckVerdict.USED, checkNotNull(checks.row("f1")).verdict)
        assertEquals(110.0, shown(190), TOLERANCE)
    }

    @Test
    fun aCheckEditedAfterItsVerdictIsEvaluatedAgain() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        fingersticks.put(fingerstick("f1", 120, 100.0))
        coordinator.reconcile()

        assertEquals(-20.0, checkNotNull(checks.row("f1")?.offsetMgDl), TOLERANCE)
        assertEquals(100.0, shown(120), TOLERANCE)
        assertEquals(1, checks.rows.size)
    }

    @Test
    fun aCheckEditedToAnotherTimeMovesItsCorrection() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        fingersticks.put(fingerstick("f1", 150, 110.0))
        coordinator.reconcile()

        assertEquals(110.0, shown(150), TOLERANCE)
        assertEquals(forward(-10.0, 0), shown(150), TOLERANCE)
        assertTrue(shown(120) > 110.0)
    }

    @Test
    fun aDeletedFingerstickRemovesItsRowAndRestoresTheSlots() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        fingersticks.remove("f1")
        coordinator.reconcile()

        assertNull(checks.row("f1"))
        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(120.0, shown(60), TOLERANCE)
        assertEquals(120.0, shown(125), TOLERANCE)
    }

    @Test
    fun settingOffReturnsTheSessionToFactoryAndOnCorrectsItAgain() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        setting.enabled.value = false
        coordinator.reconcile()

        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(CheckVerdict.USED, checkNotNull(checks.row("f1")).verdict)
        clock.epochMs = at(220)
        pipeline.onMinutes(listOf(minute(205, 120.0)))
        assertEquals(120.0, shown(205), TOLERANCE)
        clock.epochMs += 1_000

        setting.enabled.value = true
        coordinator.reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
        assertEquals(forward(-10.0, 85), shown(205), TOLERANCE)
    }

    @Test
    fun aNewSensorStartsWithNoCheckAndInheritsNothing() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000
        val newStart = EventTime(at(210), OFFSET)
        pipeline.onSessionStarted(DirectSessionStart("OTHER", "libre2", newStart))

        clock.epochMs = at(220)
        pipeline.onMinutes(listOf(DirectMinute("OTHER", 5, EventTime(at(215), OFFSET), 130.0, ReadingOrigin.BLE)))

        assertEquals(130.0, shown(5, "OTHER"), TOLERANCE)
        assertEquals(setOf("s-1"), checks.rows.map { it.sessionId }.toSet())
        assertEquals(110.0, shown(120), TOLERANCE)
    }

    @Test
    fun aNewSensorShowsFactoryValuesBeforeAndAfterThePassThatSeesIt() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 80.0))
        coordinator.reconcile()
        assertEquals(80.0, shown(120), TOLERANCE)
        clock.epochMs += 1_000
        pipeline.onSessionStarted(DirectSessionStart("OTHER", "libre2", EventTime(at(210), OFFSET)))
        clock.epochMs = at(240)

        pipeline.onMinutes(
            (0..10).map { DirectMinute("OTHER", it, EventTime(at(210 + it), OFFSET), 130.0, ReadingOrigin.BLE) },
        )

        assertEquals(130.0, shown(0, "OTHER"), TOLERANCE)
        assertEquals(130.0, shown(5, "OTHER"), TOLERANCE)
        assertEquals(130.0, shown(10, "OTHER"), TOLERANCE)
        clock.epochMs += 1_000

        coordinator.reconcile()
        pipeline.onMinutes(listOf(DirectMinute("OTHER", 15, EventTime(at(225), OFFSET), 130.0, ReadingOrigin.BLE)))

        assertEquals(130.0, shown(15, "OTHER"), TOLERANCE)
        assertEquals(130.0, shown(0, "OTHER"), TOLERANCE)
    }

    @Test
    fun theGuardedLensShowsFactoryForAnotherSerialAndNullBindsNothing() {
        val guarded = GuardedLens(IdentityCalibrationLens, clock, ids, logger)
        guarded.set(SERIAL) { factory, _, _ -> factory - 10.0 }

        assertEquals(90.0, guarded.apply(100.0, EventTime(START, OFFSET), SERIAL))
        assertEquals(100.0, guarded.apply(100.0, EventTime(START, OFFSET), "OTHER"))
        guarded.set(null) { factory, _, _ -> factory - 10.0 }
        assertEquals(100.0, guarded.apply(100.0, EventTime(START, OFFSET), SERIAL))
    }

    @Test
    fun aDeleteMadeWhileStoppedReachesLevelAOnTheFirstPassAfterRestart() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        assertEquals(110.0, shown(120), TOLERANCE)
        clock.epochMs += 1_000

        fingersticks.remove("f1")
        restartedCoordinator().reconcile()

        assertNull(checks.row("f1"))
        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(120.0, shown(60), TOLERANCE)
        assertEquals(120.0, shown(125), TOLERANCE)
    }

    @Test
    fun anExclusionMadeWhileStoppedReachesLevelAOnTheFirstPassAfterRestart() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        checks.setExcluded("f1", true)
        restartedCoordinator().reconcile()

        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(120.0, shown(60), TOLERANCE)
    }

    @Test
    fun aSettingChangeMadeWhileStoppedReachesLevelAOnTheFirstPassAfterRestart() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000

        setting.enabled.value = false
        val restarted = restartedCoordinator()
        restarted.reconcile()

        assertEquals(120.0, shown(120), TOLERANCE)
        assertEquals(120.0, shown(60), TOLERANCE)
        assertEquals(120.0, shown(125), TOLERANCE)
        clock.epochMs += 1_000

        setting.enabled.value = true
        restartedCoordinator().reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
    }

    @Test
    fun anExclusionMadeDuringAPassIsNotLost() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        coordinator.reconcile()
        clock.epochMs += 1_000
        fingersticks.put(fingerstick("f1", 120, 100.0))
        checks.beforeNextWrite = { checks.markExcluded("f1") }

        coordinator.reconcile()

        val row = checkNotNull(checks.row("f1"))
        assertTrue(row.excluded)
        assertEquals(-20.0, checkNotNull(row.offsetMgDl), TOLERANCE)
    }

    @Test
    fun aPipelineImportAndAReimportInTheSameMillisecondKeepTheLaterWrite() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        pipeline.onMinutes(listOf(minute(120, 120.0)))
        val imported = checkNotNull(level(120)).sourceRevision!!

        coordinator.reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
        val reimported = checkNotNull(level(120)).sourceRevision!!
        assertTrue(reimported > imported)

        pipeline.onMinutes(listOf(minute(120, 120.0)))

        assertTrue(checkNotNull(level(120)).sourceRevision!! > reimported)
        assertEquals(110.0, shown(120), TOLERANCE)
    }

    @Test
    fun aTooFarCheckStoresThePairedValueAndRate() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 250.0))

        coordinator.reconcile()

        val row = checkNotNull(checks.row("f1"))
        assertEquals(CheckVerdict.TOO_FAR, row.verdict)
        assertEquals(120.0, checkNotNull(row.factoryMgDl), TOLERANCE)
        assertEquals(0.0, checkNotNull(row.rateMgDlPerMin), TOLERANCE)
        assertNull(row.offsetMgDl)
    }

    @Test
    fun aNoSensorDataCheckStoresWhatIsKnown() = runTest {
        pipeline.onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))
        pipeline.onMinutes((0..100).map { minute(it, 120.0) } + minute(190, 125.0))
        clock.epochMs = at(210)
        fingersticks.put(fingerstick("f1", 190, 110.0))
        fingersticks.put(fingerstick("f2", 150, 110.0))

        coordinator.reconcile()

        val paired = checkNotNull(checks.row("f1"))
        assertEquals(CheckVerdict.NO_SENSOR_DATA, paired.verdict)
        assertEquals(125.0, checkNotNull(paired.factoryMgDl), TOLERANCE)
        assertNull(paired.rateMgDlPerMin)
        val none = checkNotNull(checks.row("f2"))
        assertEquals(CheckVerdict.NO_SENSOR_DATA, none.verdict)
        assertNull(none.factoryMgDl)
        assertNull(none.rateMgDlPerMin)
    }

    @Test
    fun aFingerstickBeforeTheSessionStartIsNotACheck() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("old", -30, 90.0))

        coordinator.reconcile()

        assertTrue(checks.rows.isEmpty())
    }

    @Test
    fun aCheckStoreFailureIsLoggedOnceWithoutValuesAndTheNextPassRecovers() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        checks.failure = LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE)

        coordinator.reconcile()

        assertEquals(1, logger.records.size)
        val record = logger.records.single()
        assertEquals("calibration.check_store_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(120.0, shown(120), TOLERANCE)
        checks.failure = null

        coordinator.reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun aLevelAWriteFailureIsLoggedOnceAndRetriedOnTheNextPass() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        glucose.failure = IllegalStateException("db")

        coordinator.reconcile()

        assertEquals(listOf("diary.glucose_write_failed"), logger.records.map { it.eventCode.value })
        glucose.failure = null
        clock.epochMs += 1_000

        coordinator.reconcile()

        assertEquals(110.0, shown(120), TOLERANCE)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun aFingerstickReadFailureIsLoggedOnce() = runTest {
        seedFlat()
        fingersticks.failure = DomainError.Storage(IllegalStateException("db"))

        coordinator.reconcile()

        assertEquals(listOf("calibration.diary_read_failed"), logger.records.map { it.eventCode.value })
    }

    @Test
    fun aDataFReadFailureIsLoggedOnce() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        readings.readFailure = LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE)

        coordinator.reconcile()

        assertEquals(listOf("calibration.check_store_failed"), logger.records.map { it.eventCode.value })
    }

    @Test
    fun cancellationPropagates() = runTest {
        seedFlat()
        fingersticks.put(fingerstick("f1", 120, 110.0))
        checks.failure = CancellationException("stop")

        assertFailsWith<CancellationException> { coordinator.reconcile() }
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun theGuardedLensFallsBackToFactoryOnceWhenTheLensThrows() {
        val guarded = GuardedLens(IdentityCalibrationLens, clock, ids, logger)
        guarded.set(SERIAL) { _, _, _ -> error("boom") }

        assertEquals(123.0, guarded.apply(123.0, EventTime(START, OFFSET), SERIAL))
        assertEquals(124.0, guarded.apply(124.0, EventTime(START, OFFSET), SERIAL))

        assertEquals(listOf("calibration.lens_failed"), logger.records.map { it.eventCode.value })
    }

    @Test
    fun runReactsToAFingerstickAndEvaluatesAPendingCheckWhenItBecomesFinal() = runTest {
        val virtual = object : Clock {
            override fun nowUtcEpochMs(): Long = at(200) + testScheduler.currentTime

            override fun currentUtcOffsetSeconds(): Int = 0
        }
        val virtualEntries = GlucoseEntryService(glucose, virtual, ids, logger)
        val live = CalibrationCoordinator(ports, virtualEntries, virtual, ids, logger)
        val livePipeline = DirectCgmPipeline(store, virtualEntries, live.calibration, virtual, ids, logger)
        livePipeline.onSessionStarted(DirectSessionStart(SERIAL, "libre2", EventTime(START, OFFSET)))
        livePipeline.onMinutes((0..220).map { minute(it, 120.0) })
        backgroundScope.launch { live.run() }
        runCurrent()

        fingersticks.put(fingerstick("f1", 195, 110.0))
        runCurrent()

        assertEquals(CheckVerdict.PENDING, checkNotNull(checks.row("f1")).verdict)
        assertEquals(120.0, shown(195), TOLERANCE)

        advanceTimeBy(10 * MINUTE_MS)
        runCurrent()

        assertEquals(CheckVerdict.USED, assertNotNull(checks.row("f1")).verdict)
        assertEquals(110.0, shown(195), TOLERANCE)
    }

    private companion object {
        const val START = 1_700_000_000_000L
        const val MINUTE_MS = 60_000L
        const val OFFSET = 3_600
        const val SERIAL = "SN1"
        const val TOLERANCE = 1e-9
    }
}
