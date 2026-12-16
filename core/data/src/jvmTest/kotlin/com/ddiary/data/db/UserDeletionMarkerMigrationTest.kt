package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserDeletionMarkerMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionNineBackfillsUserDeletionsAndAddsColumnsAndSyncCursor() {
        seedVersionNine()
        LevelADatabase.Schema.migrate(driver, oldVersion = 9, newVersion = 10).value

        val database = LevelADatabase(driver)
        assertMarkers(database)
        assertNewGlucoseColumns(database)
        assertSyncCursorRoundTrip(database)
    }

    @Test
    fun freshDatabaseHasTheNewColumnsAndSyncCursorTable() {
        LevelADatabase.Schema.create(driver).value

        val database = LevelADatabase(driver)
        assertTrue(database.syncCursorQueries.selectBySource("local_companion").executeAsList().isEmpty())
        val columns = mutableSetOf<String>()
        driver.executeQuery(
            identifier = null,
            sql = "PRAGMA table_info(glucose_reading)",
            mapper = { cursor ->
                while (cursor.next().value) {
                    cursor.getString(1)?.let(columns::add)
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        assertTrue(columns.containsAll(setOf("source_channel", "source_delta_mg_dl", "source_trend", "deleted_by")))
    }

    private fun seedVersionNine() {
        driver.execute(null, V9_GLUCOSE_TABLE_SQL, 0)
        driver.execute(null, V9_INSULIN_TABLE_SQL, 0)
        driver.execute(null, V9_GLUCOSE_ROWS_SQL, 0)
        driver.execute(null, V9_INSULIN_ROWS_SQL, 0)
    }

    private fun assertMarkers(database: LevelADatabase) {
        val glucose = database.glucoseReadingQueries.selectAllForAudit().executeAsList().associateBy { it.id }
        assertNull(glucose.getValue("glucose-active").deleted_by)
        assertEquals("user", glucose.getValue("glucose-deleted").deleted_by)
        val insulin = database.insulinDoseQueries.selectAllForAudit().executeAsList().associateBy { it.id }
        assertNull(insulin.getValue("insulin-active").deleted_by)
        assertEquals("user", insulin.getValue("insulin-deleted").deleted_by)
    }

    private fun assertNewGlucoseColumns(database: LevelADatabase) {
        database.glucoseReadingQueries.insert(
            id = "glucose-new",
            timestamp_utc_ms = 3000,
            utc_offset_sec = 0,
            mg_dl = 140.0,
            plausibility_status = "OK",
            source = "local_companion",
            external_id = "g-3",
            source_revision = 1,
            source_channel = "libre_ble",
            source_delta_mg_dl = 2.5,
            source_trend = "Flat",
            updated_at_ms = 3000,
            deleted_at_ms = null,
            deleted_by = null,
        )
        val newRow = database.glucoseReadingQueries.selectAllForAudit()
            .executeAsList()
            .single { it.id == "glucose-new" }
        assertEquals("libre_ble", newRow.source_channel)
        assertEquals(2.5, newRow.source_delta_mg_dl)
        assertEquals("Flat", newRow.source_trend)
    }

    private fun assertSyncCursorRoundTrip(database: LevelADatabase) {
        database.syncCursorQueries.insertIfMissing(
            source = "local_companion",
            cursor_value = "0",
            updated_at_ms = 1000,
        )
        database.syncCursorQueries.update(
            cursor_value = "42",
            pinned_source_id = "install-1",
            last_attempt_at_ms = 2000,
            last_success_at_ms = 1500,
            result_code = "ok",
            updated_at_ms = 2000,
            source = "local_companion",
        )
        val cursor = database.syncCursorQueries.selectBySource("local_companion").executeAsOne()
        assertEquals("42", cursor.cursor_value)
        assertEquals("install-1", cursor.pinned_source_id)
        assertEquals(2000L, cursor.last_attempt_at_ms)
        assertEquals(1500L, cursor.last_success_at_ms)
        assertEquals("ok", cursor.result_code)
        assertEquals(2000L, cursor.updated_at_ms)
    }

    private companion object {
        val V9_GLUCOSE_TABLE_SQL = """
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

        val V9_INSULIN_TABLE_SQL = """
            CREATE TABLE insulin_dose (
                id TEXT PRIMARY KEY NOT NULL,
                insulin_id TEXT NOT NULL,
                dose_units REAL NOT NULL,
                timestamp_utc_ms INTEGER NOT NULL,
                utc_offset_sec INTEGER NOT NULL,
                injection_site TEXT,
                injection_side TEXT,
                is_air_shot INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL,
                external_id TEXT,
                source_revision INTEGER,
                updated_at_ms INTEGER NOT NULL,
                deleted_at_ms INTEGER
            )
        """.trimIndent()

        const val V9_GLUCOSE_ROWS_SQL =
            "INSERT INTO glucose_reading(id, timestamp_utc_ms, utc_offset_sec, mg_dl, " +
                "plausibility_status, source, external_id, source_revision, updated_at_ms, deleted_at_ms) VALUES " +
                "('glucose-active', 1000, 0, 126.0, 'OK', 'local_companion', 'g-1', 1, 1000, NULL), " +
                "('glucose-deleted', 2000, 0, 130.0, 'OK', 'local_companion', 'g-2', 1, 2000, 5000)"

        const val V9_INSULIN_ROWS_SQL =
            "INSERT INTO insulin_dose(id, insulin_id, dose_units, timestamp_utc_ms, utc_offset_sec, " +
                "injection_site, injection_side, is_air_shot, source, external_id, source_revision, " +
                "updated_at_ms, deleted_at_ms) VALUES " +
                "('insulin-active', 'fiasp', 4.0, 1000, 0, NULL, NULL, 0, 'local_companion', 'i-1', 1, 1000, NULL), " +
                "('insulin-deleted', 'lantus', 8.0, 2000, 0, NULL, NULL, 0, 'local_companion', 'i-2', 1, " +
                "2000, 5000)"
    }
}
