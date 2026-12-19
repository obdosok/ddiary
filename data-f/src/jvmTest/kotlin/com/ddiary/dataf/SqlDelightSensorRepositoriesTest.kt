package com.ddiary.dataf

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.dataf.db.LevelFDatabase
import com.ddiary.domain.EventTime
import java.util.Properties
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightSensorRepositoriesTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelFDatabase.Schema)
    private val database = LevelFDatabase(driver)
    private val dispatcher = UnconfinedTestDispatcher()
    private var counter = 0
    private val ids = object : IdGenerator {
        override fun nextId(): String = "id-${++counter}"
    }
    private val clock = object : Clock {
        override fun nowUtcEpochMs(): Long = NOW_MS

        override fun currentUtcOffsetSeconds(): Int = 0
    }
    private val sessions = SqlDelightSensorSessionRepository(database, ids, dispatcher)
    private val readings = SqlDelightSensorReadingRepository(database, clock, dispatcher)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun startOrResumeOfTheSameSerialTwiceKeepsOneRow() = runTest {
        val first = sessions.startOrResume("SER1", "libre2", EventTime(1_000, 3_600))
        val second = sessions.startOrResume("SER1", "libre2", EventTime(9_000, 7_200))

        assertEquals(first, second)
        assertEquals(1, database.sensorSessionQueries.selectOpen().executeAsList().size)
        assertEquals(EventTime(1_000, 3_600), first.startedAt)
    }

    @Test
    fun aNewSerialEndsTheOpenSessionInTheSameTransaction() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(1_000, 0))
        sessions.startOrResume("SER2", "libre2", EventTime(5_000, 0))

        assertEquals(5_000, sessions.findBySerial("SER1")?.endedAtMs)
        assertNull(sessions.findBySerial("SER2")?.endedAtMs)
        assertEquals("SER2", sessions.observeCurrent().first()?.serial)
    }

    @Test
    fun resumingAnEndedSerialDoesNotReopenIt() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(1_000, 0))
        sessions.end("SER1", EventTime(2_000, 0))

        val resumed = sessions.startOrResume("SER1", "libre2", EventTime(3_000, 0))

        assertEquals(2_000, resumed.endedAtMs)
        assertNull(sessions.observeCurrent().first())
    }

    @Test
    fun updateStateAndEndSetStateAndTimes() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(1_000, 0))

        sessions.updateState("SER1", "active", EventTime(2_000, 0))
        assertEquals("active", sessions.findBySerial("SER1")?.state)
        assertEquals(2_000, sessions.findBySerial("SER1")?.updatedAtMs)

        sessions.end("SER1", EventTime(3_000, 0))
        sessions.end("SER1", EventTime(4_000, 0))
        assertEquals(3_000, sessions.findBySerial("SER1")?.endedAtMs)
    }

    @Test
    fun observeCurrentEmitsOnEveryChange() = runTest {
        val seen = mutableListOf<String?>()
        sessions.startOrResume("SER1", "libre2", EventTime(1_000, 0))
        seen += sessions.observeCurrent().first()?.state
        sessions.updateState("SER1", "active", EventTime(2_000, 0))
        seen += sessions.observeCurrent().first()?.state
        sessions.end("SER1", EventTime(3_000, 0))
        seen += sessions.observeCurrent().first()?.state

        assertEquals(listOf("started", "active", null), seen)
    }

    @Test
    fun unknownSerialIsATypedError() = runTest {
        val sessionError = assertFailsWith<LevelFStorageException> {
            sessions.updateState("NOPE", "active", EventTime(1, 0))
        }
        val readingError = assertFailsWith<LevelFStorageException> {
            readings.upsertAll("NOPE", listOf(reading(1, 1_000, 100.0, ReadingOrigin.BLE)))
        }

        assertEquals(LevelFStorageException.Reason.UNKNOWN_SESSION, sessionError.reason)
        assertEquals(LevelFStorageException.Reason.UNKNOWN_SESSION, readingError.reason)
        assertEquals(emptyList(), readings.readBetween("NOPE", 0, 10_000))
        assertNull(readings.latest("NOPE"))
    }

    @Test
    fun storageFailureSurfacesOnceAsTheTypedError() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(1_000, 0))
        driver.close()

        val failure = assertFailsWith<LevelFStorageException> { sessions.findBySerial("SER1") }
        assertEquals(LevelFStorageException.Reason.DATABASE_FAILURE, failure.reason)
        assertEquals(null, failure.cause?.cause as? LevelFStorageException)
        assertFailsWith<LevelFStorageException> { readings.latest("SER1") }
        assertFailsWith<LevelFStorageException> {
            readings.upsertAll("SER1", listOf(reading(1, 1_000, 100.0, ReadingOrigin.BLE)))
        }
    }

    @Test
    fun storageCallRethrowsCancellationUnwrapped() {
        assertFailsWith<CancellationException> { storageCall { throw CancellationException("cancelled") } }
    }

    @Test
    fun observeCurrentStorageFailureSurfacesOnceAsTheTypedError() = runTest {
        driver.close()

        val failure = assertFailsWith<LevelFStorageException> { sessions.observeCurrent().first() }
        assertEquals(LevelFStorageException.Reason.DATABASE_FAILURE, failure.reason)
        assertNotNull(failure.cause)
        assertFalse(failure.cause is LevelFStorageException)
    }

    @Test
    fun wrapStorageFailuresRethrowsCancellationUnwrapped() = runTest {
        val upstream = flow<Int> { throw CancellationException("cancelled") }.wrapStorageFailures()

        assertFailsWith<CancellationException> { upstream.first() }
    }

    @Test
    fun upsertIsIdempotent() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(0, 0))
        val batch = listOf(
            reading(1, 60_000, 100.5, ReadingOrigin.NFC_HISTORY),
            reading(2, 120_000, 101.5, ReadingOrigin.NFC_HISTORY),
        )

        readings.upsertAll("SER1", batch)
        readings.upsertAll("SER1", batch)

        assertEquals(batch, readings.readBetween("SER1", 0, 1_000_000))
    }

    @Test
    fun originPriorityDecidesWhichValueStays() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(0, 0))

        readings.upsertAll("SER1", listOf(reading(1, 60_000, 100.0, ReadingOrigin.NFC_HISTORY)))
        readings.upsertAll("SER1", listOf(reading(1, 60_000, 110.0, ReadingOrigin.NFC_TREND)))
        assertEquals(110.0, readings.latest("SER1")?.factoryMgDl)
        readings.upsertAll("SER1", listOf(reading(1, 60_000, 120.0, ReadingOrigin.BLE)))
        assertEquals(120.0, readings.latest("SER1")?.factoryMgDl)

        readings.upsertAll("SER1", listOf(reading(1, 60_000, 130.0, ReadingOrigin.NFC_TREND)))
        readings.upsertAll("SER1", listOf(reading(1, 60_000, 140.0, ReadingOrigin.NFC_HISTORY)))
        readings.upsertAll("SER1", listOf(reading(1, 60_000, 150.0, ReadingOrigin.BLE)))

        assertEquals(listOf(reading(1, 60_000, 120.0, ReadingOrigin.BLE)), readings.readBetween("SER1", 0, 1_000_000))
        assertEquals(1, database.sensorReadingQueries.selectLatest("id-1").executeAsList().size)
    }

    @Test
    fun readBetweenIncludesFromAndExcludesTo() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(0, 0))
        readings.upsertAll(
            "SER1",
            listOf(
                reading(3, 180_000, 3.0, ReadingOrigin.BLE),
                reading(1, 60_000, 1.0, ReadingOrigin.BLE),
                reading(2, 120_000, 2.0, ReadingOrigin.BLE),
            ),
        )

        val range = readings.readBetween("SER1", 60_000, 180_000)

        assertEquals(listOf(1, 2), range.map { it.sensorMinute })
        assertEquals(3, readings.latest("SER1")?.sensorMinute)
    }

    @Test
    fun readingsAreScopedToTheirSession() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(0, 0))
        sessions.startOrResume("SER2", "libre2", EventTime(0, 0))
        readings.upsertAll("SER1", listOf(reading(1, 60_000, 1.0, ReadingOrigin.BLE)))
        readings.upsertAll("SER2", listOf(reading(1, 60_000, 2.0, ReadingOrigin.BLE)))

        assertEquals(1.0, readings.latest("SER1")?.factoryMgDl)
        assertEquals(2.0, readings.latest("SER2")?.factoryMgDl)
    }

    @Test
    fun factoryValuesAreStoredUnroundedWithTheirOffset() = runTest {
        sessions.startOrResume("SER1", "libre2", EventTime(0, 0))
        val stored = SensorReading(1, EventTime(60_000, -18_000), 123.456, ReadingOrigin.BLE)

        readings.upsertAll("SER1", listOf(stored))

        assertEquals(stored, readings.latest("SER1"))
        assertEquals(123.456, database.sensorReadingQueries.selectLatest("id-1").executeAsOne().factory_mg_dl)
    }

    @Test
    fun databaseRejectsASecondOpenSession() {
        database.sensorSessionQueries.insert("a", "S1", "libre2", 1, "started", 0, 1)

        assertFailsWith<Exception> { database.sensorSessionQueries.insert("b", "S2", "libre2", 2, "started", 0, 2) }
    }

    private fun reading(minute: Int, timeMs: Long, mgDl: Double, origin: ReadingOrigin) =
        SensorReading(minute, EventTime(timeMs, 3_600), mgDl, origin)

    private companion object {
        const val NOW_MS = 1_800_000_000_000
    }
}
