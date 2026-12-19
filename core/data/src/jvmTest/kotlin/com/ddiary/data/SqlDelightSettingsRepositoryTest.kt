package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InjectionSite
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
    fun persistsDisplayUnitAsStableStorageCodes() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        assertEquals("mg_dl", storedDisplayUnit())

        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        assertEquals("mmol_l", storedDisplayUnit())

        repository.setDisplayUnit(DisplayUnit.MG_DL)
        assertEquals("mg_dl", storedDisplayUnit())
    }

    @Test
    fun missingRowReadsAsDefaultsAndIsRecreatedByAWrite() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        driver.execute(null, "DELETE FROM user_settings", 0)

        assertEquals(DisplayUnit.MG_DL, repository.observeDisplayUnit().first())

        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        assertEquals(DisplayUnit.MMOL_L, repository.observeDisplayUnit().first())
        assertEquals(1L, storedSettingsRowCount())
    }

    @Test
    fun upsertKeepsDefaultInjectionSiteUntouched() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        driver.execute(null, "UPDATE user_settings SET default_injection_site = 'arm-left' WHERE id = 1", 0)

        repository.setDisplayUnit(DisplayUnit.MMOL_L)

        assertEquals("mmol_l", storedDisplayUnit())
        assertEquals("arm-left", storedDefaultInjectionSite())
    }

    @Test
    fun observesNullDefaultInjectionSiteByDefaultAndPersistsChangesAcrossRepositoryInstances() =
        runTest {
            val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

            assertEquals(null, repository.observeDefaultInjectionSite().first())

            repository.setDefaultInjectionSite(InjectionSite.ABDOMEN)

            val reopened = SqlDelightSettingsRepository(database, StandardTestDispatcher(testScheduler))
            assertEquals(InjectionSite.ABDOMEN, reopened.observeDefaultInjectionSite().first())

            reopened.setDefaultInjectionSite(InjectionSite("custom-site-id"))
            assertEquals(InjectionSite("custom-site-id"), repository.observeDefaultInjectionSite().first())

            reopened.setDefaultInjectionSite(null)
            assertEquals(null, repository.observeDefaultInjectionSite().first())
        }

    @Test
    fun defaultInjectionSiteUpsertKeepsDisplayUnitUntouchedAndEmitsUpdates() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        val emissions = Channel<InjectionSite?>(Channel.UNLIMITED)
        backgroundScope.launch {
            repository.observeDefaultInjectionSite().collect { emissions.send(it) }
        }
        runCurrent()
        assertEquals(null, emissions.receive())

        repository.setDefaultInjectionSite(InjectionSite.THIGH)
        runCurrent()

        assertEquals(InjectionSite.THIGH, emissions.receive())
        assertEquals(DisplayUnit.MMOL_L, repository.observeDisplayUnit().first())
        assertEquals("mmol_l", storedDisplayUnit())
        assertEquals("thigh", storedDefaultInjectionSite())

        repository.setDisplayUnit(DisplayUnit.MG_DL)
        assertEquals("thigh", storedDefaultInjectionSite())
        repository.setDefaultInjectionSite(null)
        assertEquals("mg_dl", storedDisplayUnit())
        assertEquals(null, storedDefaultInjectionSite())
    }

    @Test
    fun missingRowReadsAsNullDefaultSiteAndIsRecreatedByDefaultSiteWrite() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        driver.execute(null, "DELETE FROM user_settings", 0)

        assertEquals(null, repository.observeDefaultInjectionSite().first())

        repository.setDefaultInjectionSite(InjectionSite.ARM)
        assertEquals(InjectionSite.ARM, repository.observeDefaultInjectionSite().first())
        assertEquals(DisplayUnit.MG_DL, repository.observeDisplayUnit().first())
        assertEquals(1L, storedSettingsRowCount())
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

    @Test
    fun observesTheAirShotWindowDefaultTwoAndPersistsEveryAllowedValue() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        assertEquals(2, repository.observeAirShotWindowMinutes().first())

        listOf(1, 3, 5, 2).forEach { minutes ->
            repository.setAirShotWindowMinutes(minutes)
            assertEquals(minutes, repository.observeAirShotWindowMinutes().first())
            assertEquals(minutes.toLong(), storedAirShotWindowMinutes())
        }

        val reopened = SqlDelightSettingsRepository(database, StandardTestDispatcher(testScheduler))
        reopened.setAirShotWindowMinutes(3)
        assertEquals(3, repository.observeAirShotWindowMinutes().first())
    }

    @Test
    fun airShotWindowWriteEmitsAndLeavesTheOtherSettingsUntouched() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.setDisplayUnit(DisplayUnit.MMOL_L)
        repository.setDefaultInjectionSite(InjectionSite.THIGH)
        val emissions = Channel<Int>(Channel.UNLIMITED)
        backgroundScope.launch {
            repository.observeAirShotWindowMinutes().collect { emissions.send(it) }
        }
        runCurrent()
        assertEquals(2, emissions.receive())

        repository.setAirShotWindowMinutes(5)
        runCurrent()

        assertEquals(5, emissions.receive())
        assertEquals("mmol_l", storedDisplayUnit())
        assertEquals("thigh", storedDefaultInjectionSite())

        repository.setDisplayUnit(DisplayUnit.MG_DL)
        repository.setDefaultInjectionSite(null)
        assertEquals(5L, storedAirShotWindowMinutes())
    }

    @Test
    fun missingRowReadsTheAirShotWindowAsTwoAndIsRecreatedByAWindowWrite() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))
        driver.execute(null, "DELETE FROM user_settings", 0)

        assertEquals(2, repository.observeAirShotWindowMinutes().first())

        repository.setAirShotWindowMinutes(1)
        assertEquals(1, repository.observeAirShotWindowMinutes().first())
        assertEquals("mg_dl", storedDisplayUnit())
        assertEquals(1L, storedSettingsRowCount())
    }

    @Test
    fun airShotWindowOutsideTheAllowedSetIsRejectedAndLeavesTheStoredValue() = runTest {
        val repository = SqlDelightSettingsRepository(database, UnconfinedTestDispatcher(testScheduler))

        val rejected = runCatching { repository.setAirShotWindowMinutes(4) }.isFailure

        assertTrue(rejected, "the CHECK constraint must reject 4 minutes")
        assertEquals(2, repository.observeAirShotWindowMinutes().first())
    }

    private fun storedAirShotWindowMinutes(): Long? {
        var value: Long? = null
        driver.executeQuery(
            identifier = null,
            sql = "SELECT air_shot_window_minutes FROM user_settings WHERE id = 1",
            mapper = { cursor ->
                if (cursor.next().value) value = cursor.getLong(0)
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return value
    }

    private fun storedDisplayUnit(): String? = querySingleString("SELECT display_unit FROM user_settings WHERE id = 1")

    private fun storedDefaultInjectionSite(): String? =
        querySingleString("SELECT default_injection_site FROM user_settings WHERE id = 1")

    private fun storedSettingsRowCount(): Long {
        var count = 0L
        driver.executeQuery(
            identifier = null,
            sql = "SELECT COUNT(*) FROM user_settings",
            mapper = { cursor ->
                if (cursor.next().value) count = cursor.getLong(0) ?: 0L
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return count
    }

    private fun querySingleString(sql: String): String? {
        var value: String? = null
        driver.executeQuery(
            identifier = null,
            sql = sql,
            mapper = { cursor ->
                if (cursor.next().value) value = cursor.getString(0)
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return value
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }
}
