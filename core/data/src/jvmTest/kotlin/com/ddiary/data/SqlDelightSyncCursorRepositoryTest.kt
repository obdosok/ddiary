package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.SyncCursor
import com.ddiary.domain.SourceId
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.UnconfinedTestDispatcher

class SqlDelightSyncCursorRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun savesAndReadsBackEveryCursorField() = runTest {
        val repository = repository()
        val cursor = SyncCursor(
            source = SourceId.LOCAL_COMPANION,
            cursorValue = "1054",
            pinnedSourceId = "install-1",
            lastAttemptAtMs = 1_700_000_001_000,
            lastSuccessAtMs = 1_700_000_000_500,
            resultCode = "ok",
            updatedAtMs = 1_700_000_001_000,
        )

        repository.save(cursor)

        assertEquals(cursor, repository.find(SourceId.LOCAL_COMPANION))
        assertEquals(cursor, repository.observeCursor(SourceId.LOCAL_COMPANION).first())
        assertEquals(listOf(cursor), database.syncCursorQueries.selectBySource("local_companion").executeAsList().map {
            SyncCursor(
                source = SourceId(it.source),
                cursorValue = it.cursor_value,
                pinnedSourceId = it.pinned_source_id,
                lastAttemptAtMs = it.last_attempt_at_ms,
                lastSuccessAtMs = it.last_success_at_ms,
                resultCode = it.result_code,
                updatedAtMs = it.updated_at_ms,
            )
        })
    }

    @Test
    fun savingAgainUpsertsTheSameSourceAndLeavesOthersUntouched() = runTest {
        val repository = repository()
        val first = SyncCursor(
            source = SourceId.LOCAL_COMPANION,
            cursorValue = "10",
            pinnedSourceId = "install-1",
            lastAttemptAtMs = 1_000,
            lastSuccessAtMs = 900,
            resultCode = "error",
            updatedAtMs = 1_000,
        )
        val other = SyncCursor(
            source = SourceId.NIGHTSCOUT,
            cursorValue = "2026-12-15T10:00:00Z",
            pinnedSourceId = null,
            lastAttemptAtMs = null,
            lastSuccessAtMs = null,
            resultCode = null,
            updatedAtMs = 2_000,
        )
        repository.save(first)
        repository.save(other)
        val second = first.copy(
            cursorValue = "20",
            pinnedSourceId = "install-2",
            lastAttemptAtMs = 3_000,
            lastSuccessAtMs = 2_500,
            resultCode = "ok",
            updatedAtMs = 3_000,
        )

        repository.save(second)

        assertEquals(second, repository.find(SourceId.LOCAL_COMPANION))
        assertEquals(other, repository.find(SourceId.NIGHTSCOUT))
        assertEquals(2, database.syncCursorQueries.selectBySource("local_companion").executeAsList().size +
            database.syncCursorQueries.selectBySource("nightscout").executeAsList().size)
    }

    @Test
    fun unknownSourceReturnsNullAndNullableFieldsStayNull() = runTest {
        val repository = repository()
        assertNull(repository.find(SourceId.LOCAL_COMPANION))
        assertNull(repository.observeCursor(SourceId.LOCAL_COMPANION).first())
        val cursor = SyncCursor(
            source = SourceId.LOCAL_COMPANION,
            cursorValue = "0",
            pinnedSourceId = null,
            lastAttemptAtMs = null,
            lastSuccessAtMs = null,
            resultCode = null,
            updatedAtMs = 1_000,
        )

        repository.save(cursor)

        assertEquals(cursor, repository.find(SourceId.LOCAL_COMPANION))
        assertNull(cursor.pinnedSourceId)
        assertNull(cursor.lastAttemptAtMs)
        assertNull(cursor.lastSuccessAtMs)
        assertNull(cursor.resultCode)
    }

    private fun repository(): SqlDelightSyncCursorRepository =
        SqlDelightSyncCursorRepository(database, UnconfinedTestDispatcher())
}
