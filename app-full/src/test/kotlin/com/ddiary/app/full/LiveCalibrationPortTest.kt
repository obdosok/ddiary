package com.ddiary.app.full

import com.ddiary.dataf.CalibrationCheck
import com.ddiary.dataf.CalibrationCheckRepository
import com.ddiary.dataf.CheckVerdict
import com.ddiary.dataf.LevelFStorageException
import com.ddiary.dataf.ReadingOrigin
import com.ddiary.dataf.SensorReading
import com.ddiary.dataf.SensorSession
import com.ddiary.domain.EventTime
import com.ddiary.ui.full.calibration.CalibrationModel
import com.ddiary.ui.full.calibration.CheckKind
import java.time.LocalTime
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private const val HOUR_MS = 3_600_000L

private class FakeChecks : CalibrationCheckRepository {
    val rows = MutableStateFlow<List<CalibrationCheck>>(emptyList())

    override suspend fun upsert(check: CalibrationCheck) {
        rows.value = rows.value.filter { it.glucoseRecordId != check.glucoseRecordId } + check
    }

    override suspend fun upsertKeepingExclusion(check: CalibrationCheck) = upsert(check)

    override suspend fun setExcluded(glucoseRecordId: String, excluded: Boolean) {
        if (rows.value.none { it.glucoseRecordId == glucoseRecordId }) {
            throw LevelFStorageException(LevelFStorageException.Reason.UNKNOWN_CHECK)
        }
        rows.value = rows.value.map { if (it.glucoseRecordId == glucoseRecordId) it.copy(excluded = excluded) else it }
    }

    override fun observeSession(sessionId: String): Flow<List<CalibrationCheck>> =
        rows.map { all -> all.filter { it.sessionId == sessionId }.sortedBy { it.checkedAtMs } }

    override suspend fun deleteByRecord(glucoseRecordId: String) {
        rows.value = rows.value.filter { it.glucoseRecordId != glucoseRecordId }
    }
}

private class FakeSetting(var enabled: Boolean = true) : MutableCalibrationSetting {
    private val flow = MutableStateFlow(enabled)
    var failure: Throwable? = null

    override fun observeEnabled(): Flow<Boolean> = flow

    override suspend fun set(enabled: Boolean) {
        failure?.let { throw it }
        flow.value = enabled
    }
}

class LiveCalibrationPortTest {
    private val clock = CgmTestClock()
    private val sessions = FakeSessions()
    private val readings = FakeReadings()
    private val checks = FakeChecks()
    private val setting = FakeSetting()
    private val logger = CgmTestLogger()
    private val port = LiveCalibrationPort(
        sessions = sessions,
        checks = checks,
        readings = readings,
        setting = setting,
        env = CalibrationPortEnvironment(clock, ZeroOffsets, cgmLog(clock, logger), Dispatchers.Unconfined),
    )
    private val serial = "SER1"

    private fun startSession() = runBlocking {
        sessions.startOrResume(serial, "libre2", EventTime(clock.nowMs - 48 * HOUR_MS, 0))
    }

    private fun check(
        id: String,
        agoHours: Double,
        verdict: CheckVerdict = CheckVerdict.USED,
        excluded: Boolean = false,
        session: SensorSession? = sessions.observeCurrentValue(),
    ) = CalibrationCheck(
        glucoseRecordId = id,
        sessionId = session!!.id,
        checkedAtMs = clock.nowMs - (agoHours * HOUR_MS).toLong(),
        meterMgDl = 124.0,
        factoryMgDl = 146.0,
        rateMgDlPerMin = 0.1,
        verdict = verdict,
        excluded = excluded,
        offsetMgDl = if (verdict == CheckVerdict.USED) -22.0 else null,
        methodVersion = 1,
    )

    private fun model(): CalibrationModel = runBlocking { port.model.first() }

    @Test
    fun noSessionGivesTheEmptyModelWithTheSetting() {
        assertEquals(CalibrationModel(), model())
        setting.enabled = false
        runBlocking { setting.set(false) }
        assertEquals(CalibrationModel(enabled = false), model())
    }

    @Test
    fun aSessionWithoutChecksHasNoCorrectionAndNoRows() {
        startSession()
        assertEquals(CalibrationModel(), model())
    }

    @Test
    fun usedCheckGivesTheFadedCorrectionItsTimeAndTheLatestFactoryValue() {
        val session = startSession()
        runBlocking {
            checks.upsert(check("r1", agoHours = 1.0, session = session))
            readings.upsertAll(
                serial,
                listOf(SensorReading(10, EventTime(clock.nowMs - 60_000L, 0), 182.0, ReadingOrigin.NFC_HISTORY)),
            )
        }

        val correction = assertNotNull(model().correction)

        assertEquals(-22.0 * 0.5.pow(1.0 / 12.0), correction.offsetMgDl, 1e-9)
        assertEquals(182.0, correction.factoryNowMgDl)
        val expected = LocalTime.ofSecondOfDay(((clock.nowMs - HOUR_MS) / 1000) % 86_400).withSecond(0).withNano(0)
        assertEquals(expected, correction.fromTime)
    }

    @Test
    fun withoutAStoredReadingTheFactoryValueNowIsUnknown() {
        val session = startSession()
        runBlocking { checks.upsert(check("r1", agoHours = 1.0, session = session)) }
        assertNull(model().correction?.factoryNowMgDl)
    }

    @Test
    fun rowsAreNewestFirstAndCarryTheirVerdictOffsetAndExclusion() {
        val session = startSession()
        runBlocking {
            checks.upsert(check("old", agoHours = 5.0, session = session))
            checks.upsert(check("fast", agoHours = 3.0, CheckVerdict.FAST_CHANGE, session = session))
            checks.upsert(check("pending", agoHours = 0.1, CheckVerdict.PENDING, session = session))
            checks.upsert(check("far", agoHours = 4.0, CheckVerdict.TOO_FAR, session = session))
            checks.upsert(
                check("none", agoHours = 6.0, CheckVerdict.NO_SENSOR_DATA, session = session).copy(factoryMgDl = null),
            )
            checks.upsert(check("off", agoHours = 2.0, excluded = true, session = session))
        }

        val rows = model().fingersticks

        assertEquals(listOf("pending", "off", "fast", "far", "old", "none"), rows.map { it.recordId })
        assertEquals(CheckKind.PENDING, rows[0].kind)
        assertTrue(rows[1].excluded)
        assertEquals(CheckKind.FAST_CHANGE, rows[2].kind)
        assertEquals(CheckKind.TOO_FAR, rows[3].kind)
        assertEquals(-22.0, rows[4].offsetMgDl)
        assertEquals(CheckKind.NO_SENSOR_DATA, rows[5].kind)
        assertNull(rows[5].factoryMgDl)
        assertNull(rows[2].offsetMgDl)
        assertEquals(124.0, rows[0].meterMgDl)
    }

    @Test
    fun anExcludedCheckGivesNoCorrection() {
        val session = startSession()
        runBlocking { checks.upsert(check("r1", agoHours = 1.0, excluded = true, session = session)) }
        val model = model()
        assertNull(model.correction)
        assertFalse(model.calibrated)
        assertEquals(1, model.fingersticks.size)
    }

    @Test
    fun theSettingOffKeepsTheRowsButNoCorrection() {
        val session = startSession()
        runBlocking {
            checks.upsert(check("r1", agoHours = 1.0, session = session))
            setting.set(false)
        }
        val model = model()
        assertFalse(model.enabled)
        assertNull(model.correction)
        assertFalse(model.calibrated)
        assertEquals(1, model.fingersticks.size)
    }

    @Test
    fun aFadedCorrectionBelowOneMgDlIsNotCalibrated() {
        val session = startSession()
        runBlocking { checks.upsert(check("r1", agoHours = 47.0, session = session).copy(offsetMgDl = -2.0)) }
        val model = model()
        assertNotNull(model.correction)
        assertFalse(model.calibrated)
    }

    @Test
    fun checksOfAnotherSessionAreNotShown() {
        val session = startSession()
        runBlocking {
            checks.upsert(check("mine", agoHours = 1.0, session = session))
            checks.upsert(check("other", agoHours = 1.0, session = session.copy(id = "other-session")))
        }
        assertEquals(listOf("mine"), model().fingersticks.map { it.recordId })
    }

    @Test
    fun aReadingFailureLeavesTheFactoryValueUnknownAndIsLoggedOnce() {
        val session = startSession()
        val failing = LiveCalibrationPort(
            sessions = sessions,
            checks = checks,
            readings = object : com.ddiary.dataf.SensorReadingRepository by readings {
                override suspend fun latest(serial: String): SensorReading? =
                    throw LevelFStorageException(LevelFStorageException.Reason.DATABASE_FAILURE)
            },
            setting = setting,
            env = CalibrationPortEnvironment(clock, ZeroOffsets, cgmLog(clock, logger), Dispatchers.Unconfined),
        )
        runBlocking { checks.upsert(check("r1", agoHours = 1.0, session = session)) }

        val correction = assertNotNull(runBlocking { failing.model.first() }.correction)

        assertNull(correction.factoryNowMgDl)
        assertEquals(listOf("calibration.factory_now_failed"), logger.codes)
    }

    @Test
    fun setExcludedWritesTheCheckAndAMissingOneFails() {
        val session = startSession()
        runBlocking {
            checks.upsert(check("r1", agoHours = 1.0, session = session))
            port.setExcluded("r1", excluded = true)
        }
        assertTrue(checks.rows.value.single().excluded)
        assertFailsWith<LevelFStorageException> { runBlocking { port.setExcluded("missing", true) } }
    }

    @Test
    fun setEnabledWritesTheSettingAndItsFailureSurfaces() {
        runBlocking { port.setEnabled(false) }
        assertFalse(runBlocking { setting.observeEnabled().first() })
        setting.failure = IllegalStateException("commit")
        assertFailsWith<IllegalStateException> { runBlocking { port.setEnabled(true) } }
    }
}
