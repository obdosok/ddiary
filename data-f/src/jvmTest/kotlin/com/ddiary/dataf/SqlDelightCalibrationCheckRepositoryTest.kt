package com.ddiary.dataf

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.common.Clock
import com.ddiary.dataf.db.LevelFDatabase
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightCalibrationCheckRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelFDatabase.Schema)
    private val database = LevelFDatabase(driver)
    private val dispatcher = UnconfinedTestDispatcher()
    private var nowMs = 9_000L
    private val clock = object : Clock {
        override fun nowUtcEpochMs(): Long = nowMs

        override fun currentUtcOffsetSeconds(): Int = 0
    }
    private val repository = SqlDelightCalibrationCheckRepository(database, clock, dispatcher)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun upsertKeyedByGlucoseRecordIdReplacesTheRow() = runTest {
        repository.upsert(check(verdict = CheckVerdict.PENDING, offsetMgDl = null))

        repository.upsert(check(verdict = CheckVerdict.USED, offsetMgDl = 2.0))

        val rows = repository.observeSession("s1").first()
        assertEquals(listOf(check(verdict = CheckVerdict.USED, offsetMgDl = 2.0)), rows)
    }

    @Test
    fun setExcludedTogglesTheFlagAndStampsUpdatedAt() = runTest {
        repository.upsert(check())

        nowMs = 5_000
        repository.setExcluded("rec-1", true)
        assertEquals(true, repository.observeSession("s1").first().single().excluded)
        assertEquals(5_000, database.calibrationCheckQueries.selectByRecord("rec-1").executeAsOne().updated_at_ms)

        repository.setExcluded("rec-1", false)
        assertEquals(false, repository.observeSession("s1").first().single().excluded)
    }

    @Test
    fun observeSessionOrdersByCheckedAtAndReturnsOnlyItsSession() = runTest {
        repository.upsert(check(id = "b", checkedAtMs = 2_000))
        repository.upsert(check(id = "a", checkedAtMs = 1_000))
        repository.upsert(check(id = "c", sessionId = "s2", checkedAtMs = 1_500))

        val ids = repository.observeSession("s1").first().map { it.glucoseRecordId }

        assertEquals(listOf("a", "b"), ids)
    }

    @Test
    fun deleteByRecordRemovesOnlyThatRowAndIgnoresAMissingId() = runTest {
        repository.upsert(check(id = "a", checkedAtMs = 1_000))
        repository.upsert(check(id = "b", checkedAtMs = 2_000))

        repository.deleteByRecord("a")
        repository.deleteByRecord("missing")

        assertEquals(listOf("b"), repository.observeSession("s1").first().map { it.glucoseRecordId })
    }

    @Test
    fun valuesAreStoredUnrounded() = runTest {
        val value = check(
            meterMgDl = 123.456789012345,
            factoryMgDl = 98.7654321987654,
            rateMgDlPerMin = -0.123456789,
            offsetMgDl = -12.3456789012,
        )

        repository.upsert(value)

        assertEquals(listOf(value), repository.observeSession("s1").first())
    }

    @Test
    fun nullableColumnsRoundTripNull() = runTest {
        val value = check(factoryMgDl = null, rateMgDlPerMin = null, offsetMgDl = null)

        repository.upsert(value)

        assertEquals(listOf(value), repository.observeSession("s1").first())
    }

    @Test
    fun verdictsUseTheSpecCodesAndRoundTrip() = runTest {
        assertEquals(
            listOf("pending", "used", "fast_change", "no_sensor_data", "too_far"),
            CheckVerdict.entries.map { it.code },
        )
        CheckVerdict.entries.forEachIndexed { index, verdict ->
            repository.upsert(check(id = "rec-$index", checkedAtMs = index.toLong(), verdict = verdict))
        }

        assertEquals(CheckVerdict.entries, repository.observeSession("s1").first().map { it.verdict })
    }

    @Test
    fun setExcludedOfAMissingRecordIsTheTypedError() = runTest {
        val failure = assertFailsWith<LevelFStorageException> { repository.setExcluded("missing", true) }

        assertEquals(LevelFStorageException.Reason.UNKNOWN_CHECK, failure.reason)
    }

    @Test
    fun storageFailuresSurfaceOnceAsTheTypedError() = runTest {
        repository.upsert(check())
        driver.close()

        val upsert = assertFailsWith<LevelFStorageException> { repository.upsert(check(id = "rec-2")) }
        val exclude = assertFailsWith<LevelFStorageException> { repository.setExcluded("rec-1", true) }
        val delete = assertFailsWith<LevelFStorageException> { repository.deleteByRecord("rec-1") }
        val flow = assertFailsWith<LevelFStorageException> { repository.observeSession("s1").first() }

        for (failure in listOf(upsert, exclude, delete, flow)) {
            assertEquals(LevelFStorageException.Reason.DATABASE_FAILURE, failure.reason)
            assertFalse(failure.cause is LevelFStorageException)
        }
    }

    @Test
    fun noRowLeftAfterDeleteOfTheOnlyCheck() = runTest {
        repository.upsert(check())

        repository.deleteByRecord("rec-1")

        assertNull(database.calibrationCheckQueries.selectByRecord("rec-1").executeAsOneOrNull())
    }

    private fun check(
        id: String = "rec-1",
        sessionId: String = "s1",
        checkedAtMs: Long = 1_000,
        meterMgDl: Double = 100.0,
        factoryMgDl: Double? = 98.0,
        rateMgDlPerMin: Double? = 0.5,
        verdict: CheckVerdict = CheckVerdict.USED,
        excluded: Boolean = false,
        offsetMgDl: Double? = 2.0,
    ): CalibrationCheck = CalibrationCheck(
        glucoseRecordId = id,
        sessionId = sessionId,
        checkedAtMs = checkedAtMs,
        meterMgDl = meterMgDl,
        factoryMgDl = factoryMgDl,
        rateMgDlPerMin = rateMgDlPerMin,
        verdict = verdict,
        excluded = excluded,
        offsetMgDl = offsetMgDl,
        methodVersion = METHOD_VERSION,
    )

    private companion object {
        const val METHOD_VERSION = 1
    }
}
