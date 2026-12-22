package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MealTextSearchMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionThirteenAddsSearchKeysAndIndexesAndKeepsExistingRows() {
        seedVersionThirteen()
        LevelADatabase.Schema.migrate(driver, oldVersion = 13, newVersion = 14).value
        // 19.sqm adds sugars_share; this partial migration stops before it,
        // so apply it by hand to compare with the fresh schema.
        driver.execute(null, "ALTER TABLE meal_component ADD COLUMN sugars_share REAL", 0)

        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            LevelADatabase.Schema.create(freshDriver).value
            assertEquals(columnsOf(freshDriver, "meal"), columnsOf(driver, "meal"))
            assertEquals(columnsOf(freshDriver, "meal_component"), columnsOf(driver, "meal_component"))
            assertEquals(indexNamesOf(freshDriver, "meal"), indexNamesOf(driver, "meal"))
            assertEquals(indexNamesOf(freshDriver, "meal_component"), indexNamesOf(driver, "meal_component"))
        } finally {
            freshDriver.close()
        }
        assertSearchKeySchema()
        val existingMeal = LevelADatabase(driver).mealQueries.selectAllForAudit().executeAsList().single()
        assertEquals("existing meal", existingMeal.text)
        assertNull(existingMeal.search_key)
        val existingComponent = LevelADatabase(driver).mealQueries.selectComponentsByMealId("existing")
            .executeAsList()
            .single()
        assertEquals("Existing component", existingComponent.name)
        assertNull(existingComponent.name_key)
    }

    @Test
    fun freshDatabaseHasSearchKeyColumnsAndIndexes() {
        LevelADatabase.Schema.create(driver).value

        assertSearchKeySchema()
    }

    private fun assertSearchKeySchema() {
        assertEquals(
            setOf(
                "id",
                "timestamp_utc_ms",
                "utc_offset_sec",
                "source",
                "external_id",
                "source_revision",
                "updated_at_ms",
                "deleted_at_ms",
                "deleted_by",
                "text",
                "portion_factor",
                "duration_minutes",
                "photo_file_ref",
                "reported_carbs_g",
                "reported_protein_g",
                "reported_fat_g",
                "carbs_source",
                "analysis_text",
                "search_key",
            ),
            columnsOf(driver, "meal"),
        )
        assertEquals(
            setOf(
                "meal_id",
                "component_order",
                "name",
                "unit_code",
                "quantity",
                "grams_per_unit",
                "texture",
                "is_dish",
                "macro_source",
                "carbs_g",
                "protein_g",
                "fat_g",
                "name_key",
                "sugars_share",
            ),
            columnsOf(driver, "meal_component"),
        )
        assertTrue(
            indexNamesOf(driver, "meal").containsAll(
                setOf("meal_source_external_id", "meal_timestamp_utc_ms", "meal_search_key_pending"),
            ),
        )
        assertTrue(indexNamesOf(driver, "meal_component").contains("meal_component_name_key"))
    }

    private fun seedVersionThirteen() {
        driver.execute(null, V13_MEAL_TABLE_SQL, 0)
        driver.execute(null, V13_MEAL_SOURCE_INDEX_SQL, 0)
        driver.execute(null, V13_MEAL_TIME_INDEX_SQL, 0)
        driver.execute(null, V13_MEAL_COMPONENT_TABLE_SQL, 0)
        driver.execute(
            null,
            "INSERT INTO meal(id, timestamp_utc_ms, utc_offset_sec, source, external_id, source_revision, " +
                "updated_at_ms, deleted_at_ms, deleted_by, text, portion_factor, duration_minutes, " +
                "photo_file_ref, reported_carbs_g, reported_protein_g, reported_fat_g, carbs_source, analysis_text) " +
                "VALUES ('existing', 1000, 0, 'local_companion', 'ext-1', 1, 1000, NULL, NULL, " +
                "'existing meal', 1.0, NULL, NULL, NULL, NULL, NULL, NULL, NULL)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO meal_component(meal_id, component_order, name, unit_code, quantity, grams_per_unit, " +
                "texture, is_dish, macro_source, carbs_g, protein_g, fat_g) " +
                "VALUES ('existing', 0, 'Existing component', 'piece', 1.0, 50.0, NULL, 0, NULL, 10.0, 2.0, 1.0)",
            0,
        )
    }

    private fun columnsOf(target: JdbcSqliteDriver, table: String): Set<String> {
        val columns = mutableSetOf<String>()
        target.executeQuery(
            identifier = null,
            sql = "PRAGMA table_info($table)",
            mapper = { cursor ->
                while (cursor.next().value) {
                    cursor.getString(1)?.let(columns::add)
                }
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
        val V13_MEAL_TABLE_SQL = """
            CREATE TABLE meal (
                id TEXT PRIMARY KEY NOT NULL,
                timestamp_utc_ms INTEGER NOT NULL,
                utc_offset_sec INTEGER NOT NULL,
                source TEXT NOT NULL,
                external_id TEXT,
                source_revision INTEGER,
                updated_at_ms INTEGER NOT NULL,
                deleted_at_ms INTEGER,
                deleted_by TEXT,
                text TEXT NOT NULL,
                portion_factor REAL NOT NULL DEFAULT 1.0,
                duration_minutes INTEGER,
                photo_file_ref TEXT,
                reported_carbs_g REAL,
                reported_protein_g REAL,
                reported_fat_g REAL,
                carbs_source TEXT,
                analysis_text TEXT
            )
        """.trimIndent()

        val V13_MEAL_SOURCE_INDEX_SQL = """
            CREATE UNIQUE INDEX meal_source_external_id
            ON meal(source, external_id)
            WHERE external_id IS NOT NULL
        """.trimIndent()

        val V13_MEAL_TIME_INDEX_SQL = """
            CREATE INDEX meal_timestamp_utc_ms
            ON meal(timestamp_utc_ms)
        """.trimIndent()

        val V13_MEAL_COMPONENT_TABLE_SQL = """
            CREATE TABLE meal_component (
                meal_id TEXT NOT NULL,
                component_order INTEGER NOT NULL,
                name TEXT NOT NULL,
                unit_code TEXT NOT NULL,
                quantity REAL NOT NULL,
                grams_per_unit REAL,
                texture TEXT,
                is_dish INTEGER NOT NULL DEFAULT 0,
                macro_source TEXT,
                carbs_g REAL NOT NULL,
                protein_g REAL NOT NULL,
                fat_g REAL NOT NULL,
                PRIMARY KEY (meal_id, component_order)
            )
        """.trimIndent()
    }
}
