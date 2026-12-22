package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SleepMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromSchemaTwentyOneKeepsExistingRowsAndStartsSleepTablesEmptyAndUsable() {
        LevelADatabase.Schema.create(driver).value
        driver.execute(null, "DROP TABLE sleep_stage", 0)
        driver.execute(null, "DROP TABLE sleep_session", 0)
        driver.execute(
            null,
            "INSERT INTO activity_session(id, timestamp_utc_ms, utc_offset_sec, source, updated_at_ms, " +
                "end_utc_ms, type) VALUES ('a', 1000, 0, 'manual', 1, 2000, 'walking')",
            0,
        )

        LevelADatabase.Schema.migrate(driver, oldVersion = 21, newVersion = 22).value

        assertEquals(1L, rowCount("activity_session"))
        assertEquals(0L, rowCount("sleep_session"))
        assertEquals(0L, rowCount("sleep_stage"))
        assertMatchesFreshSchema("sleep_session")
        assertMatchesFreshSchema("sleep_stage")
        driver.execute(null, session("s1", externalId = "'e1'"), 0)
        driver.execute(null, stage("s1", start = 1_000, end = 2_000), 0)
        assertEquals(1L, rowCount("sleep_stage"))
    }

    @Test
    fun checksAndIndexesRejectBadSpansAndDuplicateExternalIds() {
        LevelADatabase.Schema.create(driver).value
        assertRejected(session("bad", end = 1_000))
        driver.execute(null, session("s1", externalId = "'e1'"), 0)
        assertRejected(session("s2", externalId = "'e1'"))
        driver.execute(null, session("s3"), 0)
        driver.execute(null, session("s4"), 0)
        assertRejected(stage("s1", start = 1_500, end = 1_500))
        driver.execute(null, stage("s1", start = 1_000, end = 2_000), 0)
        assertEquals(3L, rowCount("sleep_session"))
        assertEquals(1L, rowCount("sleep_stage"))
    }

    private fun assertRejected(sql: String) {
        assertTrue(runCatching { driver.execute(null, sql, 0) }.isFailure, "Accepted: $sql")
    }

    private fun session(id: String, end: Long = 9_000, externalId: String = "NULL") =
        "INSERT INTO sleep_session(id, timestamp_utc_ms, utc_offset_sec, source, external_id, updated_at_ms, " +
            "end_utc_ms) VALUES ('$id', 1000, 0, 'health_connect', $externalId, 1, $end)"

    private fun stage(sessionId: String, start: Long, end: Long) =
        "INSERT INTO sleep_stage(session_id, stage, start_utc_ms, end_utc_ms) " +
            "VALUES ('$sessionId', 'deep', $start, $end)"

    private fun assertMatchesFreshSchema(table: String) {
        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            LevelADatabase.Schema.create(freshDriver).value
            assertEquals(columnsOf(freshDriver, table), columnsOf(driver, table))
        } finally {
            freshDriver.close()
        }
    }

    private fun columnsOf(target: JdbcSqliteDriver, table: String): Set<String> {
        val columns = mutableSetOf<String>()
        target.executeQuery(
            identifier = null,
            sql = "PRAGMA table_info($table)",
            mapper = { cursor ->
                while (cursor.next().value) cursor.getString(1)?.let(columns::add)
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return columns
    }

    private fun rowCount(table: String): Long {
        var count = 0L
        driver.executeQuery(
            identifier = null,
            sql = "SELECT COUNT(*) FROM $table",
            mapper = { cursor ->
                cursor.next().value
                count = cursor.getLong(0) ?: 0L
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return count
    }
}
