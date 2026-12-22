package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MealMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionTenAddsMealTablesAndIndexes() {
        // Migration 14.sqm alters glucose and insulin indexes that this empty database does not have.
        LevelADatabase.Schema.migrate(
            driver,
            oldVersion = 10,
            newVersion = 14,
        ).value
        // 19.sqm adds sugars_share; this partial migration stops before it,
        // so apply it by hand to compare with the fresh schema.
        driver.execute(null, "ALTER TABLE meal_component ADD COLUMN sugars_share REAL", 0)

        assertMealSchema()
    }

    @Test
    fun freshDatabaseHasTheMealTablesAndIndexes() {
        LevelADatabase.Schema.create(driver).value

        assertMealSchema()
    }

    private fun assertMealSchema() {
        val database = LevelADatabase(driver)
        assertTrue(database.mealQueries.selectAllForAudit().executeAsList().isEmpty())
        assertMealColumns()
        assertComponentColumns()
        val indexes = indexNames()
        assertTrue(
            indexes.containsAll(
                setOf(
                    "meal_source_external_id",
                    "meal_timestamp_utc_ms",
                    "meal_search_key_pending",
                    "meal_component_name_key",
                ),
            ),
        )

        database.mealQueries.applySourceDelete(
            deleted_at_ms = 5_000,
            source_revision = 2,
            updated_at_ms = 5_000,
            id = "missing",
        )
        assertTrue(database.mealQueries.selectAllForAudit().executeAsList().isEmpty())
        assertNull(database.mealQueries.selectBySourceAndExternalId("local_companion", "missing").executeAsOneOrNull())
    }

    private fun assertMealColumns() {
        val mealColumns = columnsOf("meal")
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
            mealColumns,
        )
        assertFalse(mealColumns.any { it.contains("kcal") || it.contains("total") })
    }

    private fun assertComponentColumns() {
        val componentColumns = columnsOf("meal_component")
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
            componentColumns,
        )
        assertFalse(componentColumns.any { it.contains("kcal") || it.contains("total") })
    }

    private fun columnsOf(table: String): Set<String> {
        val columns = mutableSetOf<String>()
        driver.executeQuery(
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
}
