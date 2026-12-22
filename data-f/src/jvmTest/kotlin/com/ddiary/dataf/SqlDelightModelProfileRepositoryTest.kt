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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightModelProfileRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelFDatabase.Schema)
    private val database = LevelFDatabase(driver)
    private var nowMs = 9_000L
    private val clock = object : Clock {
        override fun nowUtcEpochMs(): Long = nowMs

        override fun currentUtcOffsetSeconds(): Int = 0
    }
    private val repository = SqlDelightModelProfileRepository(database, clock, UnconfinedTestDispatcher())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun profileReadsAllNullsBeforeTheFirstWrite() = runTest {
        assertEquals(ModelProfile(null, null, null, null), repository.observe().first())
    }

    @Test
    fun eachSetterWritesOnlyItsOwnColumn() = runTest {
        repository.setBodyWeight(70.5)
        nowMs = 9_500
        repository.setManualIsf(45.25)
        nowMs = 10_000
        repository.setManualCarbFactor(3.125)
        assertEquals(ModelProfile(70.5, 45.25, 3.125, 10_000), repository.observe().first())

        nowMs = 11_000
        repository.setBodyWeight(null)

        assertEquals(ModelProfile(null, 45.25, 3.125, 11_000), repository.observe().first())

        repository.setManualIsf(null)
        assertEquals(ModelProfile(null, null, 3.125, 11_000), repository.observe().first())
        repository.setManualCarbFactor(null)
        assertEquals(ModelProfile(null, null, null, 11_000), repository.observe().first())
    }

    @Test
    fun emptyingCoefficientSettersWriteOnlyTheirOwnColumnAndNullClears() = runTest {
        repository.setBodyWeight(70.0)
        nowMs = 9_500
        repository.setManualPoolKcalPerHour(150.0)
        repository.setManualLiquidKcalPerHour(240.0)
        nowMs = 10_000
        repository.setManualSolidLagMinutes(45.0)

        assertEquals(
            ModelProfile(70.0, null, null, 10_000, 150.0, 240.0, 45.0),
            repository.observe().first(),
        )

        repository.setManualPoolKcalPerHour(null)
        assertEquals(ModelProfile(70.0, null, null, 10_000, null, 240.0, 45.0), repository.observe().first())
        repository.setManualLiquidKcalPerHour(null)
        repository.setManualSolidLagMinutes(null)
        assertEquals(ModelProfile(70.0, null, null, 10_000), repository.observe().first())
    }

    @Test
    fun aZeroLagIsStoredAndNotTreatedAsCleared() = runTest {
        repository.setManualSolidLagMinutes(0.0)

        assertEquals(0.0, repository.observe().first().manualSolidLagMinutes)
    }

    @Test
    fun invalidEmptyingCoefficientsWriteNothing() = runTest {
        repository.setManualPoolKcalPerHour(120.0)
        repository.setManualLiquidKcalPerHour(180.0)
        repository.setManualSolidLagMinutes(30.0)
        val stored = repository.observe().first()
        nowMs = 12_000

        for (bad in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { repository.setManualPoolKcalPerHour(bad) }
            assertFailsWith<IllegalArgumentException> { repository.setManualLiquidKcalPerHour(bad) }
        }
        for (bad in listOf(-0.5, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { repository.setManualSolidLagMinutes(bad) }
        }

        assertEquals(stored, repository.observe().first())
    }

    @Test
    fun valuesAreStoredUnrounded() = runTest {
        repository.setBodyWeight(70.123456789012)
        repository.setManualIsf(41.987654321098)
        repository.setManualCarbFactor(3.141592653589)

        assertEquals(
            ModelProfile(70.123456789012, 41.987654321098, 3.141592653589, 9_000),
            repository.observe().first(),
        )
    }

    @Test
    fun weightBoundsAreAcceptedAndOutsideValuesWriteNothing() = runTest {
        repository.setBodyWeight(20.0)
        repository.setBodyWeight(300.0)
        repository.setBodyWeight(65.0)
        val stored = repository.observe().first()
        nowMs = 12_000

        for (bad in listOf(19.999, 300.001, 0.0, -5.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { repository.setBodyWeight(bad) }
        }

        assertEquals(stored, repository.observe().first())
    }

    @Test
    fun invalidManualValuesWriteNothing() = runTest {
        repository.setManualIsf(40.0)
        repository.setManualCarbFactor(4.0)
        val stored = repository.observe().first()
        nowMs = 12_000

        for (bad in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { repository.setManualIsf(bad) }
            assertFailsWith<IllegalArgumentException> { repository.setManualCarbFactor(bad) }
        }

        assertEquals(stored, repository.observe().first())
    }

    @Test
    fun rejectedFirstWriteLeavesNoProfileRow() = runTest {
        assertFailsWith<IllegalArgumentException> { repository.setBodyWeight(5.0) }

        assertEquals(0, database.modelProfileQueries.select().executeAsList().size)
    }

    @Test
    fun timingIsUpsertedPerInsulinAndClearRemovesIt() = runTest {
        repository.setManualTiming("novorapid", 75.0, 300.0)
        repository.setManualTiming("fiasp", 55.5, 240.0)
        nowMs = 9_700
        repository.setManualTiming("novorapid", 80.25, 330.5)

        assertEquals(
            listOf(
                ManualInsulinTiming("fiasp", 55.5, 240.0, 9_000),
                ManualInsulinTiming("novorapid", 80.25, 330.5, 9_700),
            ),
            repository.observeManualTimings().first(),
        )

        repository.clearManualTiming("fiasp")
        repository.clearManualTiming("missing")

        assertEquals(listOf("novorapid"), repository.observeManualTimings().first().map { it.insulinId })
    }

    @Test
    fun invalidTimingsWriteNothing() = runTest {
        repository.setManualTiming("novorapid", 75.0, 300.0)
        val stored = repository.observeManualTimings().first()
        nowMs = 12_000
        val invalid = listOf(
            Triple("novorapid", 0.0, 300.0),
            Triple("novorapid", -1.0, 300.0),
            Triple("novorapid", 150.0, 300.0),
            Triple("novorapid", 200.0, 300.0),
            Triple("novorapid", Double.NaN, 300.0),
            Triple("novorapid", 75.0, Double.NaN),
            Triple("novorapid", 75.0, Double.POSITIVE_INFINITY),
            Triple("", 75.0, 300.0),
            Triple("  ", 75.0, 300.0),
        )

        for ((id, peak, duration) in invalid) {
            assertFailsWith<IllegalArgumentException> { repository.setManualTiming(id, peak, duration) }
        }

        assertEquals(stored, repository.observeManualTimings().first())
    }

    @Test
    fun observersEmitAfterEachWrite() = runTest {
        val seen = mutableListOf<ModelProfile>()
        val timings = mutableListOf<Int>()
        val scope = backgroundScope + UnconfinedTestDispatcher(testScheduler)
        repository.observe().onEach { seen += it }.launchIn(scope)
        repository.observeManualTimings().onEach { timings += it.size }.launchIn(scope)

        repository.setBodyWeight(80.0)
        repository.setManualTiming("a", 60.0, 300.0)
        repository.clearManualTiming("a")

        assertEquals(listOf(null, 80.0), seen.map { it.bodyWeightKg })
        assertEquals(listOf(0, 1, 0), timings)
    }

    @Test
    fun storageFailuresSurfaceOnceAsTheTypedError() = runTest {
        repository.setBodyWeight(70.0)
        driver.close()

        val failures = listOf(
            assertFailsWith<LevelFStorageException> { repository.setBodyWeight(71.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualIsf(40.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualCarbFactor(4.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualPoolKcalPerHour(150.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualLiquidKcalPerHour(240.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualSolidLagMinutes(45.0) },
            assertFailsWith<LevelFStorageException> { repository.setManualTiming("a", 60.0, 300.0) },
            assertFailsWith<LevelFStorageException> { repository.clearManualTiming("a") },
            assertFailsWith<LevelFStorageException> { repository.observe().first() },
            assertFailsWith<LevelFStorageException> { repository.observeManualTimings().first() },
        )

        for (failure in failures) {
            assertEquals(LevelFStorageException.Reason.DATABASE_FAILURE, failure.reason)
            assertFalse(failure.cause is LevelFStorageException)
        }
    }
}
