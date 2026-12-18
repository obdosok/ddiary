package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.common.TraceId
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.MealReading
import com.ddiary.diary.PhotoRef
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class MealPhotoSweepTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val dispatcher = UnconfinedTestDispatcher()
    private val meals = SqlDelightMealRepository(database, dispatcher)
    private val requests = SqlDelightRequestCacheRepository(database, dispatcher)
    private val clock = PhotoTestClock(NOW_MS)
    private val files = MemoryPhotoFiles(clock)
    private val logger = PhotoTestLogger()
    private val store = FileMealPhotoStore(files, PhotoTestIds(), clock, logger, dispatcher)
    private val sweep = MealPhotoSweep(database, store, clock, logger, dispatcher)
    private val traceId = TraceId("trace-1")

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    private fun photo(n: Int, ageMs: Long = OLD_MS): String {
        val name = "00000000-0000-4000-8000-" + n.toString().padStart(12, '0') + ".jpg"
        files.files[name] = ByteArray(1) to NOW_MS - ageMs
        return name
    }

    private fun meal(id: String, vararg refs: String) = MealReading(
        id = id,
        meal = MealRecord(
            text = "Oats",
            components = listOf(
                MealComponent("Oats", NaturalUnit.PIECE, 1.0, Macronutrients(30.0, 5.0, 3.0)),
            ),
            source = SourceId.MANUAL,
        ),
        eventTime = EventTime(utcEpochMs = NOW_MS - 1_000, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = NOW_MS,
        photoRefs = refs.toList(),
    )

    @Test
    fun removesAnOrphanAndKeepsEveryReferencedOrFreshFile() = runTest {
        photo(1)
        val live = photo(2)
        val deletedRecently = photo(3)
        val deletedLongAgo = photo(4)
        val llmOnly = photo(5)
        val fresh = photo(6, ageMs = 60_000)
        meals.insertManual(meal("live", live))
        meals.insertManual(meal("recent", deletedRecently))
        meals.insertManual(meal("old", deletedLongAgo))
        meals.softDelete("recent", NOW_MS - MealPhotoSweep.GRACE_MS + 1)
        meals.softDelete("old", NOW_MS - MealPhotoSweep.GRACE_MS - 1)
        requests.insert(
            RequestCacheEntry(1, "h", "meal", "eggs", llmOnly, "{}", "api.example.com", "m", null),
        )

        val deleted = sweep.run(traceId)

        assertEquals(2, deleted)
        assertEquals(setOf(live, deletedRecently, llmOnly, fresh), files.files.keys)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun keepsAllThreePhotosOfAMealAndRemovesAnOrphan() = runTest {
        val refs = listOf(photo(1), photo(2), photo(3))
        photo(4)
        meals.insertManual(meal("m", *refs.toTypedArray()))

        assertEquals(1, sweep.run(traceId))
        assertEquals(refs.toSet(), files.files.keys)
    }

    @Test
    fun aRestoredMealKeepsItsPhoto() = runTest {
        val ref = photo(1)
        meals.insertManual(meal("m", ref))
        meals.softDelete("m", NOW_MS - 2 * MealPhotoSweep.GRACE_MS)
        meals.restore("m")

        assertEquals(0, sweep.run(traceId))
        assertEquals(setOf(ref), files.files.keys)
    }

    @Test
    fun aFileExactlyAtTheGraceAgeIsOldEnoughToDelete() = runTest {
        photo(1, ageMs = MealPhotoSweep.GRACE_MS)
        photo(2, ageMs = MealPhotoSweep.GRACE_MS - 1)

        assertEquals(1, sweep.run(traceId))
        assertEquals(1, files.files.size)
    }

    @Test
    fun anEmptyDirectoryMakesNoDatabaseQuery() = runTest {
        driver.close()

        assertEquals(0, sweep.run(traceId))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun onlyFreshFilesMakeNoDatabaseQuery() = runTest {
        photo(1, ageMs = 60_000)
        driver.close()

        assertEquals(0, sweep.run(traceId))
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun deletesStaleTempFilesAndKeepsFreshOnes() = runTest {
        val kept = photo(1, ageMs = 60_000)
        files.files["stale.jpg.tmp"] = ByteArray(1) to NOW_MS - OLD_MS
        files.files["fresh.jpg.tmp"] = ByteArray(1) to NOW_MS - 60_000

        assertEquals(1, sweep.run(traceId))
        assertEquals(setOf(kept, "fresh.jpg.tmp"), files.files.keys)
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun updateWritesReplacesAndClearsThePhotoList() = runTest {
        val ref = photo(1)
        val other = photo(2)
        meals.insertManual(meal("m"))

        meals.update(meal("m", ref, other))
        assertEquals(listOf(ref, other), meals.findActiveById("m")?.photoRefs)
        meals.update(meal("m", other))
        assertEquals(listOf(other), meals.findActiveById("m")?.photoRefs)
        meals.update(meal("m"))
        assertEquals(emptyList(), meals.findActiveById("m")?.photoRefs)
    }

    @Test
    fun aFailingStoreListingDeletesNothingAndIsLoggedByTheStoreOnly() = runTest {
        photo(1)
        files.failure = PhotoStorageException(java.io.IOException("disk"))

        assertEquals(0, sweep.run(traceId))
        assertEquals(1, logger.records.size)
        assertEquals("data.photo_storage_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun aDatabaseFailureIsLoggedOnceAndDeletesNothing() = runTest {
        photo(1)
        driver.close()

        assertEquals(0, sweep.run(traceId))
        assertEquals(1, logger.records.size)
        assertEquals("data.photo_sweep_failed", logger.records.single().eventCode.value)
        assertEquals(1, files.files.size)
    }

    private companion object {
        const val NOW_MS = 1_700_000_000_000L
        const val OLD_MS = 2 * MealPhotoSweep.GRACE_MS
    }
}
