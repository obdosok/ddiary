package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class SqlDelightInsulinCatalogRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun observesTheTenBuiltInInsulinsInCatalogOrder() = runTest {
        val entries = repository().observeEntries().first()

        assertEquals(EXPECTED_BUILT_INS, entries)
    }

    @Test
    fun keepsCustomRowsNonBuiltInAfterBuiltIns() = runTest {
        driver.execute(
            null,
            "INSERT INTO insulin_catalog(id, name, category, onset, peak, total_duration, is_builtin, catalog_order) " +
                "VALUES ('custom-1', 'Custom', 'BOLUS', NULL, NULL, NULL, 0, 11)",
            0,
        )

        val entries = repository().observeEntries().first()

        assertEquals(11, entries.size)
        assertEquals(
            InsulinCatalogEntry(
                id = "custom-1",
                name = "Custom",
                category = InsulinCategory.BOLUS,
                onset = null,
                peak = null,
                totalDuration = null,
                isBuiltIn = false,
            ),
            entries.last(),
        )
    }

    @Test
    fun observationRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInsulinCatalogRepository(database, dispatcher)

        repository.observeEntries().first()

        assertTrue(dispatcher.dispatchCount > 0, "observeEntries() must run on the injected I/O dispatcher")
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightInsulinCatalogRepository =
        SqlDelightInsulinCatalogRepository(database, StandardTestDispatcher(testScheduler))

    private companion object {
        // Expected values copied verbatim from docs/spec.md section 5.2.
        val EXPECTED_BUILT_INS = listOf(
            bolus("fiasp", "Fiasp", "~5 min", "30–90 min", "3–5 h"),
            bolus("lyumjev", "Lyumjev", "~5–10 min", "60–180 min", "3–5 h"),
            bolus("novorapid", "NovoRapid", "10–20 min", "60–180 min", "3–5 h"),
            bolus("humalog", "Humalog", "10–20 min", "30–120 min", "2–5 h"),
            bolus("apidra", "Apidra", "10–20 min", "60–90 min", "3–5 h"),
            basal("lantus", "Lantus"),
            basal("toujeo", "Toujeo"),
            basal("tresiba", "Tresiba"),
            basal("protaphane", "Protaphane"),
            basal("levemir", "Levemir"),
        )

        fun bolus(id: String, name: String, onset: String, peak: String, totalDuration: String) =
            InsulinCatalogEntry(
                id = id,
                name = name,
                category = InsulinCategory.BOLUS,
                onset = onset,
                peak = peak,
                totalDuration = totalDuration,
                isBuiltIn = true,
            )

        fun basal(id: String, name: String) = InsulinCatalogEntry(
            id = id,
            name = name,
            category = InsulinCategory.BASAL,
            onset = null,
            peak = null,
            totalDuration = null,
            isBuiltIn = true,
        )
    }
}
