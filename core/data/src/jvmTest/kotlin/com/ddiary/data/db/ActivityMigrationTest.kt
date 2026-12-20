package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ActivityMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionEighteenKeepsExistingRowsAndStartsActivityTablesEmpty() {
        LevelADatabase.Schema.create(driver).value
        driver.execute(null, "DROP TABLE activity_sample", 0)
        driver.execute(null, "DROP TABLE activity_session", 0)
        driver.execute(
            null,
            "INSERT INTO insulin_dose(id, insulin_id, dose_units, timestamp_utc_ms, utc_offset_sec, source, " +
                "updated_at_ms) VALUES ('dose-1', 'novorapid', 4.0, 1000, 0, 'manual', 1000)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO nfc_pen(serial, model, insulin_id, last_read_utc_ms, updated_at_ms) " +
                "VALUES ('s1', 'NovoPen 6', 'novorapid', 1, 1)",
            0,
        )

        LevelADatabase.Schema.migrate(driver, oldVersion = 18, newVersion = 19).value

        assertEquals(1L, rowCount("insulin_dose"))
        assertEquals(1L, rowCount("nfc_pen"))
        assertEquals(0L, rowCount("activity_sample"))
        assertEquals(0L, rowCount("activity_session"))
        assertMatchesFreshSchema("activity_sample")
        assertMatchesFreshSchema("activity_session")
    }

    @Test
    fun checksRejectAnUnknownMetricAnUnknownIntensityAndAnEndNotAfterStart() {
        LevelADatabase.Schema.create(driver).value

        assertRejected(sample(metric = "calories"))
        assertRejected(session(intensity = "'extreme'"))
        assertRejected(session(end = 1_000))
        assertRejected(session(end = 999))
        driver.execute(null, sample(metric = "steps"), 0)
        driver.execute(null, session(intensity = "'light'"), 0)
        driver.execute(null, session(id = "null-intensity", intensity = "NULL"), 0)
        assertEquals(1L, rowCount("activity_sample"))
        assertEquals(2L, rowCount("activity_session"))
    }

    @Test
    fun uniqueIndexesRejectADuplicateMinuteAndADuplicateExternalIdButAllowManyNullExternalIds() {
        LevelADatabase.Schema.create(driver).value
        driver.execute(null, sample(), 0)
        assertRejected(sample(id = "s2"))
        driver.execute(null, session(id = "a", externalId = "'e1'"), 0)
        assertRejected(session(id = "b", externalId = "'e1'"))
        driver.execute(null, session(id = "c", externalId = "NULL"), 0)
        driver.execute(null, session(id = "d", externalId = "NULL"), 0)
        assertEquals(3L, rowCount("activity_session"))
    }

    private fun assertRejected(sql: String) {
        assertTrue(runCatching { driver.execute(null, sql, 0) }.isFailure, "Accepted: $sql")
    }

    private fun sample(id: String = "s1", metric: String = "heart_rate") =
        "INSERT INTO activity_sample(id, timestamp_utc_ms, utc_offset_sec, source, updated_at_ms, metric, value) " +
            "VALUES ('$id', 60000, 0, 'manual', 1, '$metric', 70.0)"

    private fun session(
        id: String = "x",
        end: Long = 2_000,
        intensity: String = "NULL",
        externalId: String = "NULL",
    ) = "INSERT INTO activity_session(id, timestamp_utc_ms, utc_offset_sec, source, external_id, updated_at_ms, " +
        "end_utc_ms, type, intensity) VALUES ('$id', 1000, 0, 'manual', $externalId, 1, $end, 'walking', $intensity)"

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
