package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.DataChange
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.diary.SyncCursor
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightDataChangeStreamTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val stream = SqlDelightDataChangeStream(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun everyMappedKindIsEmittedByARealWrite() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        SqlDelightGlucoseRepository(database, dispatcher).save(glucose("g1"))
        assertEquals(setOf(DataChange.GLUCOSE), seen.toSet())
        SqlDelightInsulinRepository(database, dispatcher).save(insulin("i1"))
        assertEquals(setOf(DataChange.GLUCOSE, DataChange.INSULIN), seen.toSet())
        SqlDelightMealRepository(database, dispatcher).insertManual(meal("m1"))
        assertEquals(setOf(DataChange.GLUCOSE, DataChange.INSULIN, DataChange.MEAL), seen.toSet())
        SqlDelightSettingsRepository(database, dispatcher).setDisplayUnit(DisplayUnit.MMOL_L)
        assertEquals(DataChange.entries.toSet(), seen.toSet())
        job.cancel()
    }

    @Test
    fun transactionEmitsOnlyAfterCommit() = runTest {
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        database.transaction {
            insertGlucose("g1")
            assertEquals(emptyList(), seen)
        }

        assertEquals(setOf(DataChange.GLUCOSE), seen.toSet())
        job.cancel()
    }

    @Test
    fun rolledBackTransactionEmitsNothing() = runTest {
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        database.transaction {
            insertGlucose("g1")
            rollback()
        }
        assertFailsWith<IllegalStateException> {
            database.transaction {
                insertGlucose("g2")
                error("boom")
            }
        }

        assertEquals(emptyList(), seen)
        job.cancel()
    }

    @Test
    fun nestedTransactionEmitsOnceAfterOuterCommit() = runTest {
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        database.transaction {
            insertGlucose("g1")
            database.transaction { insertGlucose("g2") }
            assertEquals(emptyList(), seen)
        }

        assertEquals(listOf(DataChange.GLUCOSE), seen)
        job.cancel()
    }

    @Test
    fun nestedTransactionRolledBackByOuterEmitsNothing() = runTest {
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        assertFailsWith<IllegalStateException> {
            database.transaction {
                database.transaction { insertGlucose("g1") }
                error("boom")
            }
        }

        assertEquals(emptyList(), seen)
        job.cancel()
    }

    @Test
    fun everyMappedTableEmitsItsOwnKind() = runTest {
        for ((table, kind) in SqlDelightDataChangeStream.TABLE_KINDS) {
            val seen = mutableListOf<DataChange>()
            val job = collect(seen)

            driver.notifyListeners(table)

            assertEquals(listOf(kind), seen, table)
            job.cancel()
        }
    }

    @Test
    fun everySchemaTableIsMappedOrExplicitlyUnmapped() {
        val tables = schemaTables()
        val mapped = SqlDelightDataChangeStream.TABLE_KINDS.map { it.first }.toSet()

        assertEquals(emptySet(), mapped - tables, "mapped tables missing from the schema")
        assertEquals(emptySet(), UNMAPPED - tables, "unmapped tables missing from the schema")
        assertEquals(emptySet(), tables - mapped - UNMAPPED, "schema tables neither mapped nor unmapped")
    }

    @Test
    fun unmappedTableEmitsNothing() = runTest {
        val seen = mutableListOf<DataChange>()
        val job = collect(seen)

        SqlDelightSyncCursorRepository(database, UnconfinedTestDispatcher(testScheduler)).save(
            SyncCursor(SourceId.LOCAL_COMPANION, "1", null, null, null, null, 1_000),
        )

        assertEquals(emptyList(), seen)
        job.cancel()
    }

    @Test
    fun cancellingOneSubscriberKeepsTheOtherReceiving() = runTest {
        val first = mutableListOf<DataChange>()
        val second = mutableListOf<DataChange>()
        val firstJob = collect(first)
        val secondJob = collect(second)

        database.transaction { insertGlucose("g1") }
        assertEquals(setOf(DataChange.GLUCOSE), first.toSet())
        assertEquals(setOf(DataChange.GLUCOSE), second.toSet())

        firstJob.cancel()
        first.clear()
        database.transaction { insertGlucose("g2") }

        assertEquals(emptyList(), first)
        assertEquals(setOf(DataChange.GLUCOSE), second.toSet())
        secondJob.cancel()
    }

    @Test
    fun subscriberThatNeverCollectsDoesNotBlockTheWriter() = runTest {
        val idle = stream.observeChanges()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val job = backgroundScope.launch(dispatcher, start = CoroutineStart.UNDISPATCHED) {
            idle.collect { awaitCancellation() }
        }

        repeat(50) { database.transaction { insertGlucose("g$it") } }

        assertEquals(50, database.glucoseReadingQueries.selectVisible().executeAsList().size)
        job.cancel()
    }

    private fun TestScope.collect(into: MutableList<DataChange>): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            stream.observeChanges().collect { into += it }
        }

    private fun schemaTables(): Set<String> {
        val names = mutableSetOf<String>()
        driver.executeQuery(
            identifier = null,
            sql = "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'",
            mapper = { cursor ->
                while (cursor.next().value) {
                    cursor.getString(0)?.let(names::add)
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return names
    }

    private fun insertGlucose(id: String) {
        database.glucoseReadingQueries.insert(
            id = id,
            timestamp_utc_ms = 1_700_000_000_000,
            utc_offset_sec = 7200,
            mg_dl = 126.0,
            plausibility_status = GlucosePlausibilityStatus.OK.name,
            source = "manual",
            external_id = null,
            source_revision = null,
            source_channel = null,
            source_delta_mg_dl = null,
            source_trend = null,
            updated_at_ms = 1_700_000_001_000,
            deleted_at_ms = null,
            deleted_by = null,
        )
    }

    private fun glucose(id: String) = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(126.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = 1_700_000_000_000, utcOffsetSeconds = 7200),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 1_700_000_001_000,
    )

    private fun insulin(id: String) = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(1_700_000_000_000, 7200),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 1_700_000_001_000,
    )

    private fun meal(id: String) = MealReading(
        id = id,
        meal = MealRecord(text = "Oats", components = emptyList()),
        eventTime = EventTime(utcEpochMs = 1_700_000_000_000, utcOffsetSeconds = 7_200),
        externalId = null,
        updatedAtMs = 1_700_000_001_000,
    )

    private companion object {
        /** Tables that deliberately emit nothing; a new table must be mapped or listed here. */
        val UNMAPPED = setOf(
            "activity_sample",
            "activity_session",
            "favourite",
            "favourite_component",
            "food_default",
            "llm_request",
            "nfc_pen",
            "sleep_session",
            "sleep_stage",
            "sync_cursor",
        )
    }
}
