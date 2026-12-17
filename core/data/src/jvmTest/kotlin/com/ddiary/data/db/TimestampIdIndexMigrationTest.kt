package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class TimestampIdIndexMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionFourteenAddsIdToTimestampIndexesAndKeepsRows() {
        LevelADatabase.Schema.create(driver).value
        // Version 14 differs from version 15 only in the three timestamp indexes, so it is rebuilt here.
        driver.execute(null, "DROP INDEX glucose_reading_timestamp_utc_ms", 0)
        driver.execute(null, "CREATE INDEX glucose_reading_timestamp_utc_ms ON glucose_reading(timestamp_utc_ms)", 0)
        driver.execute(null, "DROP INDEX insulin_dose_timestamp_utc_ms", 0)
        driver.execute(null, "CREATE INDEX insulin_dose_timestamp_utc_ms ON insulin_dose(timestamp_utc_ms)", 0)
        driver.execute(null, "DROP INDEX meal_timestamp_utc_ms", 0)
        driver.execute(null, "CREATE INDEX meal_timestamp_utc_ms ON meal(timestamp_utc_ms)", 0)
        driver.execute(
            null,
            "INSERT INTO glucose_reading(id, timestamp_utc_ms, utc_offset_sec, mg_dl, plausibility_status, " +
                "source, updated_at_ms) VALUES ('existing', 1000, 0, 120.0, 'OK', 'manual', 1000)",
            0,
        )
        assertEquals(listOf("timestamp_utc_ms"), indexColumns("glucose_reading_timestamp_utc_ms"))

        LevelADatabase.Schema.migrate(driver, oldVersion = 14, newVersion = 15).value

        assertTimestampIdIndexes()
        assertEquals(1L, rowCount("glucose_reading"))
    }

    @Test
    fun freshDatabaseIndexesTimestampWithId() {
        LevelADatabase.Schema.create(driver).value

        assertTimestampIdIndexes()
    }

    private fun assertTimestampIdIndexes() {
        assertEquals(listOf("timestamp_utc_ms", "id"), indexColumns("glucose_reading_timestamp_utc_ms"))
        assertEquals(listOf("timestamp_utc_ms", "id"), indexColumns("insulin_dose_timestamp_utc_ms"))
        assertEquals(listOf("timestamp_utc_ms", "id"), indexColumns("meal_timestamp_utc_ms"))
    }

    private fun indexColumns(index: String): List<String> {
        val columns = mutableListOf<String>()
        driver.executeQuery(
            identifier = null,
            sql = "PRAGMA index_info($index)",
            mapper = { cursor ->
                while (cursor.next().value) {
                    cursor.getString(2)?.let(columns::add)
                }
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
                if (cursor.next().value) {
                    count = cursor.getLong(0) ?: 0L
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return count
    }
}
