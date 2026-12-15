package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.domain.glucose.DisplayUnit
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class SqlDelightSettingsRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun observesMgDlByDefaultAndPersistsChangesAcrossRepositoryInstances() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

        assertEquals(DisplayUnit.MG_DL, repository.observeDisplayUnit().first())

        repository.setDisplayUnit(DisplayUnit.MMOL_L)

        val reopened = SqlDelightSettingsRepository(database, StandardTestDispatcher(testScheduler))
        assertEquals(DisplayUnit.MMOL_L, reopened.observeDisplayUnit().first())
        reopened.setDisplayUnit(DisplayUnit.MG_DL)
        assertEquals(DisplayUnit.MG_DL, repository.observeDisplayUnit().first())
    }

    @Test
    fun observationEmitsTheNewUnitAfterAWrite() = runTest {
        val repository = SqlDelightSettingsRepository(database, StandardTestDispatcher(testScheduler))
        val emissions = Channel<DisplayUnit>(Channel.UNLIMITED)
        backgroundScope.launch {
            repository.observeDisplayUnit().collect { emissions.send(it) }
        }
        runCurrent()
        assertEquals(DisplayUnit.MG_DL, emissions.receive())

        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        runCurrent()

        assertEquals(DisplayUnit.MMOL_L, emissions.receive())
    }

    @Test
    fun writeAndObservationRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightSettingsRepository(database, dispatcher)

        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        val dispatchesAfterWrite = dispatcher.dispatchCount
        repository.observeDisplayUnit().first()

        assertTrue(dispatchesAfterWrite > 0, "setDisplayUnit() must run on the injected I/O dispatcher")
        assertTrue(dispatcher.dispatchCount > dispatchesAfterWrite, "observeDisplayUnit() must use it too")
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }
}
