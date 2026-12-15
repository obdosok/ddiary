package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

class HistoryIndexMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionThreeAddsTheTimestampIndexes() {
        driver.execute(null, V1_GLUCOSE_TABLE_SQL, 0)
        LevelADatabase.Schema.migrate(driver, oldVersion = 1, newVersion = 2).value
        LevelADatabase.Schema.migrate(driver, oldVersion = 2, newVersion = 3).value

        LevelADatabase.Schema.migrate(driver, oldVersion = 3, newVersion = 4).value

        assertTrue(indexNames().containsAll(TIMESTAMP_INDEXES))
    }

    @Test
    fun freshDatabaseHasTheTimestampIndexes() {
        LevelADatabase.Schema.create(driver).value

        assertTrue(indexNames().containsAll(TIMESTAMP_INDEXES))
    }

    private fun indexNames(): Set<String> {
        val names = mutableSetOf<String>()
        driver.executeQuery(
            identifier = null,
            sql = "SELECT name FROM sqlite_master WHERE type = 'index'",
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

    private companion object {
        val TIMESTAMP_INDEXES = setOf(
            "glucose_reading_timestamp_utc_ms",
            "insulin_dose_timestamp_utc_ms",
        )

        val V1_GLUCOSE_TABLE_SQL = """
            CREATE TABLE glucose_reading (
                id TEXT PRIMARY KEY NOT NULL,
                timestamp_utc_ms INTEGER NOT NULL,
                utc_offset_sec INTEGER NOT NULL,
                mg_dl REAL NOT NULL,
                plausibility_status TEXT NOT NULL,
                source TEXT NOT NULL,
                external_id TEXT,
                source_revision INTEGER,
                updated_at_ms INTEGER NOT NULL,
                deleted_at_ms INTEGER
            )
        """.trimIndent()
    }
}
