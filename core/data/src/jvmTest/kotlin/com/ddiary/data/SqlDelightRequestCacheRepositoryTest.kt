package com.ddiary.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightRequestCacheRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    private fun entry(
        hash: String,
        createdAtMs: Long,
        savedMealId: String? = null,
        json: String = "{}",
        mode: String = "meal",
    ) = RequestCacheEntry(
        createdAtMs = createdAtMs,
        requestHash = hash,
        mode = mode,
        inputText = "two eggs",
        photoFileRef = "photos/a.jpg",
        responseJson = json,
        providerHost = "api.example.com",
        model = "m1",
        savedMealId = savedMealId,
    )

    @Test
    fun insertsAndFindsByHashWithEveryField() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))
        val stored = entry("a", 100).copy(photoFileRef = null)

        repository.insert(stored)
        repository.insert(entry("b", 200))

        assertEquals(stored, repository.findByHash("a"))
        assertEquals(entry("b", 200), repository.findByHash("b"))
        assertNull(repository.findByHash("missing"))
    }

    @Test
    fun repeatedHashReplacesTheRowNewestWins() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.insert(entry("a", 100, json = "{\"v\":1}"))

        repository.insert(entry("a", 300, json = "{\"v\":2}"))

        assertEquals(entry("a", 300, json = "{\"v\":2}"), repository.findByHash("a"))
        assertEquals(1, rowCount())
    }

    @Test
    fun keepsOnlyTheNewestTwentyAndDeletesOlderOnInsert() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))

        (1..25).forEach { repository.insert(entry("h$it", it.toLong())) }

        assertEquals(20, rowCount())
        assertNull(repository.findByHash("h5"))
        assertEquals("h6", repository.findByHash("h6")?.requestHash)
        assertEquals("h25", repository.findByHash("h25")?.requestHash)
    }

    @Test
    fun anInsertOlderThanTheNewestTwentyIsTrimmedImmediately() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))
        (101..120).forEach { repository.insert(entry("h$it", it.toLong())) }

        repository.insert(entry("ancient", 1))

        assertNull(repository.findByHash("ancient"))
        assertEquals(20, rowCount())
    }

    @Test
    fun latestUnsavedSinceSkipsSavedAndOlderRowsAndPicksTheNewest() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.insert(entry("old", 10))
        repository.insert(entry("saved", 30, savedMealId = "m1"))
        repository.insert(entry("mid", 20))
        repository.insert(entry("newest", 25))

        assertEquals("newest", repository.latestUnsavedSince(15)?.requestHash)
        assertEquals("newest", repository.latestUnsavedSince(25)?.requestHash)
        assertNull(repository.latestUnsavedSince(26))
    }

    @Test
    fun markSavedLinksTheMealAndIgnoresUnknownHashes() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))
        repository.insert(entry("a", 10))

        repository.markSaved("unknown", "m0")
        repository.markSaved("a", "m1")

        assertEquals("m1", repository.findByHash("a")?.savedMealId)
        assertNull(repository.latestUnsavedSince(0))
    }

    @Test
    fun anUnknownModeIsRejectedByTheDatabase() = runTest {
        val repository = SqlDelightRequestCacheRepository(database, UnconfinedTestDispatcher(testScheduler))

        val rejected = runCatching { repository.insert(entry("a", 1, mode = "chat")) }.isFailure

        assertTrue(rejected, "llm_request.mode must be meal or label")
        assertEquals(0, rowCount())
    }

    private fun rowCount(): Int {
        var count = 0
        driver.executeQuery(
            null,
            "SELECT COUNT(*) FROM llm_request",
            { cursor ->
                if (cursor.next().value) count = (cursor.getLong(0) ?: 0L).toInt()
                QueryResult.Unit
            },
            0,
        ).value
        return count
    }
}
