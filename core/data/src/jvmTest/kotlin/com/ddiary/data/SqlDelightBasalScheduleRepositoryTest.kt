package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.insulin.InsulinUnits
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SqlDelightBasalScheduleRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun isOffByDefault() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, UnconfinedTestDispatcher(testScheduler))

        assertNull(repository.observeSchedule().first())
    }

    @Test
    fun savesAndReadsOneAndTwoDosesWithTheUnroundedDose() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, UnconfinedTestDispatcher(testScheduler))

        repository.save(onceDaily())
        val savedOnce = repository.observeSchedule().first()
        assertEquals(onceDaily(), savedOnce)
        assertEquals(13.75, savedOnce?.doses?.single()?.standardDose?.units)

        repository.save(twiceDaily())
        val savedTwice = repository.observeSchedule().first()
        assertEquals(twiceDaily(), savedTwice)
        assertEquals(listOf(13.75, 10.25), savedTwice?.doses?.map { it.standardDose.units })
    }

    @Test
    fun savingNullClearsTheSchedule() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.save(onceDaily())

        repository.save(null)

        assertNull(repository.observeSchedule().first())
        assertEquals(0, database.basalScheduleQueries.selectAll().executeAsList().size)
    }

    @Test
    fun replacingTwoDosesWithOneLeavesASingleRow() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.save(twiceDaily())

        repository.save(onceDaily())

        assertEquals(onceDaily(), repository.observeSchedule().first())
        assertEquals(1, database.basalScheduleQueries.selectAll().executeAsList().size)
    }

    @Test
    fun observationEmitsTheNewScheduleAfterASave() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, StandardTestDispatcher(testScheduler))
        val emissions = Channel<BasalSchedule?>(Channel.UNLIMITED)
        backgroundScope.launch {
            repository.observeSchedule().collect { emissions.send(it) }
        }
        runCurrent()
        assertNull(emissions.receive())

        repository.save(onceDaily())
        runCurrent()

        assertEquals(onceDaily(), emissions.receive())
    }

    @Test
    fun persistsAcrossRepositoryInstances() = runTest {
        val repository = SqlDelightBasalScheduleRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.save(twiceDaily())

        val reopened = SqlDelightBasalScheduleRepository(database, StandardTestDispatcher(testScheduler))

        assertEquals(twiceDaily(), reopened.observeSchedule().first())
    }

    private fun onceDaily(): BasalSchedule = BasalSchedule(
        insulinId = "tresiba",
        doses = listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75))),
    )

    private fun twiceDaily(): BasalSchedule = BasalSchedule(
        insulinId = "levemir",
        doses = listOf(
            ScheduledBasalDose(8 * 60, InsulinUnits(13.75)),
            ScheduledBasalDose(20 * 60, InsulinUnits(10.25)),
        ),
    )
}
