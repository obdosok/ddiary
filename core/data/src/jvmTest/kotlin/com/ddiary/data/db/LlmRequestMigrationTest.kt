package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LlmRequestMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionFifteenMatchesTheFreshSchemaAndKeepsSettings() {
        LevelADatabase.Schema.create(driver).value
        driver.execute(null, "DROP TABLE user_settings", 0)
        driver.execute(
            null,
            "CREATE TABLE user_settings (id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1), " +
                "display_unit TEXT NOT NULL DEFAULT 'mg_dl' CHECK (display_unit IN ('mg_dl', 'mmol_l')), " +
                "default_injection_site TEXT)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO user_settings(id, display_unit, default_injection_site) VALUES (1, 'mmol_l', 'thigh')",
            0,
        )
        driver.execute(null, "DROP TABLE llm_request", 0)
        // Version 15 predates meal_photo, nfc_pen and the activity and sleep tables; the fresh schema has them.
        driver.execute(null, "DROP TABLE meal_photo", 0)
        driver.execute(null, "DROP TABLE nfc_pen", 0)
        driver.execute(null, "DROP TABLE activity_sample", 0)
        driver.execute(null, "DROP TABLE activity_session", 0)
        driver.execute(null, "DROP TABLE sleep_stage", 0)
        driver.execute(null, "DROP TABLE sleep_session", 0)
        for (table in listOf("food_default", "meal_component", "favourite_component")) {
            driver.execute(null, "ALTER TABLE $table DROP COLUMN sugars_share", 0)
        }

        LevelADatabase.Schema.migrate(driver, oldVersion = 15, newVersion = LevelADatabase.Schema.version).value

        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            LevelADatabase.Schema.create(freshDriver).value
            assertEquals(columnsOf(freshDriver, "llm_request"), columnsOf(driver, "llm_request"))
            assertEquals(columnsOf(freshDriver, "user_settings"), columnsOf(driver, "user_settings"))
            assertEquals(indexNamesOf(freshDriver, "llm_request"), indexNamesOf(driver, "llm_request"))
        } finally {
            freshDriver.close()
        }
        val settings = LevelADatabase(driver).userSettingsQueries
        assertEquals("mmol_l", settings.selectDisplayUnit().executeAsOne())
        assertEquals("thigh", settings.selectDefaultInjectionSite().executeAsOne().default_injection_site)
        val ai = settings.selectAiSettings().executeAsOne()
        assertNull(ai.llm_provider)
        assertNull(ai.llm_base_url)
        assertNull(ai.llm_model)
        assertNull(ai.llm_consent_host)
        assertNull(ai.llm_consent_at_ms)
        assertLlmRequestSchema()
    }

    @Test
    fun freshDatabaseHasTheLlmRequestTable() {
        LevelADatabase.Schema.create(driver).value

        assertLlmRequestSchema()
    }

    private fun assertLlmRequestSchema() {
        assertEquals(
            setOf(
                "id", "created_at_ms", "request_hash", "mode", "input_text", "photo_file_ref",
                "response_json", "provider_host", "model", "saved_meal_id",
            ),
            columnsOf(driver, "llm_request"),
        )
        assertTrue(
            indexNamesOf(driver, "llm_request").containsAll(
                setOf("llm_request_request_hash", "llm_request_created_at_ms"),
            ),
        )
        assertEquals(
            setOf(
                "id", "display_unit", "default_injection_site", "llm_provider", "llm_base_url", "llm_model",
                "llm_consent_host", "llm_consent_at_ms", "air_shot_window_minutes",
            ),
            columnsOf(driver, "user_settings"),
        )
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

    private fun indexNamesOf(target: JdbcSqliteDriver, table: String): Set<String> {
        val names = mutableSetOf<String>()
        target.executeQuery(
            identifier = null,
            sql = "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = '$table'",
            mapper = { cursor ->
                while (cursor.next().value) cursor.getString(0)?.let(names::add)
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        return names
    }
}
