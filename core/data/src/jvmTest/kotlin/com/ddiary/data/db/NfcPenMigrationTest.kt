package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NfcPenMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionSeventeenKeepsSettingsAndInsulinAndDefaultsTheWindowToTwo() {
        LevelADatabase.Schema.create(driver).value
        recreateVersionSeventeenSettings()
        driver.execute(null, "DROP TABLE nfc_pen", 0)
        insertInsulinDose()

        LevelADatabase.Schema.migrate(driver, oldVersion = 17, newVersion = 18).value

        val settings = LevelADatabase(driver).userSettingsQueries
        assertEquals("mmol_l", settings.selectDisplayUnit().executeAsOne())
        assertEquals("thigh", settings.selectDefaultInjectionSite().executeAsOne().default_injection_site)
        assertEquals(2L, settings.selectAirShotWindowMinutes().executeAsOne())
        assertEquals(1L, rowCount("insulin_dose"))
        assertMatchesFreshSchema("user_settings")
        assertMatchesFreshSchema("nfc_pen")
    }

    @Test
    fun freshDatabaseHasTheNfcPenTableAndTheWindowDefault() {
        LevelADatabase.Schema.create(driver).value

        assertEquals(
            setOf("serial", "model", "insulin_id", "last_read_utc_ms", "updated_at_ms", "deleted_at_ms"),
            columnsOf(driver, "nfc_pen"),
        )
        assertEquals(0L, rowCount("nfc_pen"))
        assertEquals(2L, LevelADatabase(driver).userSettingsQueries.selectAirShotWindowMinutes().executeAsOne())
    }

    @Test
    fun migratedWindowAcceptsOnlyOneTwoThreeOrFive() {
        LevelADatabase.Schema.create(driver).value
        recreateVersionSeventeenSettings()
        driver.execute(null, "DROP TABLE nfc_pen", 0)

        LevelADatabase.Schema.migrate(driver, oldVersion = 17, newVersion = 18).value

        val rejected = runCatching {
            driver.execute(null, "UPDATE user_settings SET air_shot_window_minutes = 4 WHERE id = 1", 0)
        }.isFailure
        assertTrue(rejected, "4 minutes is not an allowed air-shot window")

        listOf(1, 3, 5).forEach { minutes ->
            driver.execute(null, "UPDATE user_settings SET air_shot_window_minutes = $minutes WHERE id = 1", 0)
            assertEquals(
                minutes.toLong(),
                LevelADatabase(driver).userSettingsQueries.selectAirShotWindowMinutes().executeAsOne(),
            )
        }
    }

    private fun recreateVersionSeventeenSettings() {
        driver.execute(null, "DROP TABLE user_settings", 0)
        driver.execute(
            null,
            "CREATE TABLE user_settings (id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1), " +
                "display_unit TEXT NOT NULL DEFAULT 'mg_dl' CHECK (display_unit IN ('mg_dl', 'mmol_l')), " +
                "default_injection_site TEXT, llm_provider TEXT, llm_base_url TEXT, llm_model TEXT, " +
                "llm_consent_host TEXT, llm_consent_at_ms INTEGER)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO user_settings(id, display_unit, default_injection_site) " +
                "VALUES (1, 'mmol_l', 'thigh')",
            0,
        )
    }

    private fun insertInsulinDose() {
        driver.execute(
            null,
            "INSERT INTO insulin_dose(id, insulin_id, dose_units, timestamp_utc_ms, utc_offset_sec, source, " +
                "updated_at_ms) VALUES ('dose-1', 'novorapid', 4.0, 1000, 0, 'manual', 1000)",
            0,
        )
    }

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
