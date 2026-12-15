package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.domain.insulin.InjectionSite
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class SqlDelightInjectionSiteRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun startsEmptyAndObservesCustomSitesInSiteOrderIncludingHidden() = runTest {
        val repository = repository()

        assertTrue(repository.observeSites().first().isEmpty())

        repository.insertCustom(CustomInjectionSite("site-1", "Abdomen, lipodystrophy zone"))
        repository.insertCustom(CustomInjectionSite("site-2", "Left arm"))
        repository.setHidden("site-2", hidden = true)

        assertEquals(
            listOf(
                CustomInjectionSite("site-1", "Abdomen, lipodystrophy zone", isHidden = false),
                CustomInjectionSite("site-2", "Left arm", isHidden = true),
            ),
            repository.observeSites().first(),
        )
    }

    @Test
    fun insertsWithSiteOrderAfterTheCurrentMaximum() = runTest {
        val repository = repository()

        repository.insertCustom(CustomInjectionSite("site-1", "First"))
        repository.insertCustom(CustomInjectionSite("site-2", "Second"))

        val rows = database.injectionSiteQueries.selectAll().executeAsList()
        assertEquals(listOf("site-1", "site-2"), rows.map { it.id })
        assertEquals(listOf(1L, 2L), rows.map { it.site_order })
        assertEquals(listOf(0L, 0L), rows.map { it.is_hidden })
    }

    @Test
    fun renameKeepsIdOrderAndHiddenFlag() = runTest {
        val repository = repository()
        repository.insertCustom(CustomInjectionSite("site-1", "First"))
        repository.insertCustom(CustomInjectionSite("site-2", "Second"))
        repository.setHidden("site-1", hidden = true)

        repository.renameCustom("site-1", "Renamed")

        assertEquals(
            listOf(
                CustomInjectionSite("site-1", "Renamed", isHidden = true),
                CustomInjectionSite("site-2", "Second", isHidden = false),
            ),
            repository.observeSites().first(),
        )
        val row = database.injectionSiteQueries.selectAll().executeAsList().single { it.id == "site-1" }
        assertEquals(1L, row.site_order)
    }

    @Test
    fun hideKeepsTheRowAndClearsTheDefaultSiteWhenItMatches() = runTest {
        val sites = repository()
        val settings = SettingsRepository()
        sites.insertCustom(CustomInjectionSite("site-1", "First"))
        sites.insertCustom(CustomInjectionSite("site-2", "Second"))
        settings.setDefaultInjectionSite(InjectionSite("site-1"))

        sites.setHidden("site-1", hidden = true)

        val hidden = sites.observeSites().first().single { it.id == "site-1" }
        assertTrue(hidden.isHidden)
        assertNull(settings.observeDefaultInjectionSite().first())

        settings.setDefaultInjectionSite(InjectionSite("site-1"))
        sites.setHidden("site-2", hidden = true)
        assertEquals(InjectionSite("site-1"), settings.observeDefaultInjectionSite().first())
    }

    @Test
    fun persistsCustomSitesAcrossRepositoryInstances() = runTest {
        val repository = repository()
        repository.insertCustom(CustomInjectionSite("site-1", "Abdomen, lipodystrophy zone"))

        val reopened = SqlDelightInjectionSiteRepository(
            database,
            StandardTestDispatcher(testScheduler),
        )

        assertEquals(
            listOf(CustomInjectionSite("site-1", "Abdomen, lipodystrophy zone")),
            reopened.observeSites().first(),
        )
        assertFalse(reopened.observeSites().first().single().isHidden)
    }

    @Test
    fun rejectsAnUnknownHiddenValue() {
        val rejected = runCatching {
            driver.execute(
                null,
                "INSERT INTO injection_site(id, name, is_hidden, site_order) VALUES ('site-1', 'Bad', 2, 1)",
                0,
            )
        }.isFailure

        assertTrue(rejected, "is_hidden must be 0 or 1")
    }

    @Test
    fun observationAndWritesRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInjectionSiteRepository(database, dispatcher)
        val site = CustomInjectionSite("site-1", "First")

        repository.observeSites().first()
        val afterObserve = dispatcher.dispatchCount
        repository.insertCustom(site)
        val afterInsert = dispatcher.dispatchCount
        repository.renameCustom(site.id, "Renamed")
        val afterRename = dispatcher.dispatchCount
        repository.setHidden(site.id, hidden = true)

        assertTrue(afterObserve > 0, "observeSites() must run on the injected I/O dispatcher")
        assertTrue(afterInsert > afterObserve, "insertCustom() must use it too")
        assertTrue(afterRename > afterInsert, "renameCustom() must use it too")
        assertTrue(dispatcher.dispatchCount > afterRename, "setHidden() must use it too")
    }

    private fun TestScope.repository(): SqlDelightInjectionSiteRepository =
        SqlDelightInjectionSiteRepository(database, StandardTestDispatcher(testScheduler))

    private fun TestScope.SettingsRepository(): SqlDelightSettingsRepository =
        SqlDelightSettingsRepository(database, StandardTestDispatcher(testScheduler))

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }
}
