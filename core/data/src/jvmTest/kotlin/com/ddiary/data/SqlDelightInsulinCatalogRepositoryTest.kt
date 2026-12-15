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
import kotlin.test.assertFalse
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
    fun insertsCustomEntriesAfterTheCurrentMaximumOrderAndKeepsBuiltInsIntact() = runTest {
        val repository = repository()
        val first = custom("custom-1", "Custom One", InsulinCategory.BOLUS, onset = "~5 min")
        val second = custom("custom-2", "Custom Two", InsulinCategory.BASAL, isHidden = true)

        repository.insertCustom(first)
        repository.insertCustom(second)

        val entries = repository.observeEntries().first()
        assertEquals(12, entries.size)
        assertEquals(EXPECTED_BUILT_INS, entries.take(10))
        assertEquals(first.copy(isBuiltIn = false, isHidden = false), entries[10])
        assertEquals(second.copy(isBuiltIn = false, isHidden = false), entries[11])
        val rows = database.insulinCatalogQueries.selectAll().executeAsList()
        val firstRow = rows.single { it.id == "custom-1" }
        assertEquals(0L, firstRow.is_builtin)
        assertEquals(11L, firstRow.catalog_order)
        assertEquals(0L, firstRow.is_hidden)
        val secondRow = rows.single { it.id == "custom-2" }
        assertEquals(0L, secondRow.is_builtin)
        assertEquals(12L, secondRow.catalog_order)
        assertEquals(0L, secondRow.is_hidden)
    }

    @Test
    fun updatesACustomEntryAndChangesItsCategoryOnlyWhenAllowed() = runTest {
        val repository = repository()
        val original = custom("custom-1", "Custom", InsulinCategory.BOLUS)
        repository.insertCustom(original)
        repository.setHidden("custom-1", hidden = true)

        repository.updateCustom(
            original.copy(
                name = "Renamed",
                category = InsulinCategory.BASAL,
                onset = "  ~10 min ",
                peak = "45 min",
                totalDuration = "4 h",
            ),
            changeCategory = false,
        )
        val kept = repository.observeEntries().first().single { it.id == "custom-1" }
        assertEquals("Renamed", kept.name)
        assertEquals(InsulinCategory.BOLUS, kept.category)
        assertEquals("  ~10 min ", kept.onset)
        assertEquals("45 min", kept.peak)
        assertEquals("4 h", kept.totalDuration)
        assertTrue(kept.isHidden)

        repository.updateCustom(kept.copy(category = InsulinCategory.BASAL), changeCategory = true)

        val changed = repository.observeEntries().first().single { it.id == "custom-1" }
        assertEquals(InsulinCategory.BASAL, changed.category)
        val row = database.insulinCatalogQueries.selectAll().executeAsList().single { it.id == "custom-1" }
        assertEquals(11L, row.catalog_order)
        assertEquals(0L, row.is_builtin)
        assertEquals(1L, row.is_hidden)
    }

    @Test
    fun builtInRowsAreNeverChangedByCustomQueries() = runTest {
        val repository = repository()
        val fiasp = EXPECTED_BUILT_INS.first()

        repository.updateCustom(
            fiasp.copy(name = "Changed", category = InsulinCategory.BASAL, onset = "x"),
            changeCategory = true,
        )
        repository.setHidden(fiasp.id, hidden = true)

        val stored = repository.observeEntries().first().first()
        assertEquals(fiasp, stored)
    }

    @Test
    fun setHiddenKeepsTheRowInObservationsAndCanBeCleared() = runTest {
        val repository = repository()
        val entry = custom("custom-1", "Custom", InsulinCategory.BASAL)
        repository.insertCustom(entry)

        repository.setHidden("custom-1", hidden = true)

        val hidden = repository.observeEntries().first().single { it.id == "custom-1" }
        assertTrue(hidden.isHidden)
        val row = database.insulinCatalogQueries.selectAll().executeAsList().single { it.id == "custom-1" }
        assertEquals(1L, row.is_hidden)

        repository.setHidden("custom-1", hidden = false)

        assertFalse(repository.observeEntries().first().single { it.id == "custom-1" }.isHidden)
    }

    @Test
    fun observationAndCustomWritesRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightInsulinCatalogRepository(database, dispatcher)
        val entry = custom("custom-1", "Custom", InsulinCategory.BOLUS)

        repository.observeEntries().first()
        val afterObserve = dispatcher.dispatchCount
        repository.insertCustom(entry)
        val afterInsert = dispatcher.dispatchCount
        repository.updateCustom(entry.copy(name = "Renamed"), changeCategory = false)
        val afterUpdate = dispatcher.dispatchCount
        repository.setHidden(entry.id, hidden = true)

        assertTrue(afterObserve > 0, "observeEntries() must run on the injected I/O dispatcher")
        assertTrue(afterInsert > afterObserve, "insertCustom() must use it too")
        assertTrue(afterUpdate > afterInsert, "updateCustom() must use it too")
        assertTrue(dispatcher.dispatchCount > afterUpdate, "setHidden() must use it too")
    }

    private fun custom(
        id: String,
        name: String,
        category: InsulinCategory,
        onset: String? = null,
        isHidden: Boolean = false,
    ) = InsulinCatalogEntry(
        id = id,
        name = name,
        category = category,
        onset = onset,
        peak = null,
        totalDuration = null,
        isBuiltIn = false,
        isHidden = isHidden,
    )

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
