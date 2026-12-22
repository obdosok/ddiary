package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FavouriteMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionTwelveAddsTheFavouriteTablesAndIndexes() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 12, newVersion = 13).value
        // 19.sqm adds sugars_share; this partial migration stops before it,
        // so apply it by hand to compare with the fresh schema.
        driver.execute(null, "ALTER TABLE favourite_component ADD COLUMN sugars_share REAL", 0)

        val freshDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            LevelADatabase.Schema.create(freshDriver).value
            assertEquals(columnsOf(freshDriver, "favourite"), columnsOf(driver, "favourite"))
            assertEquals(columnsOf(freshDriver, "favourite_component"), columnsOf(driver, "favourite_component"))
            assertEquals(indexNamesOf(freshDriver, "favourite"), indexNamesOf(driver, "favourite"))
        } finally {
            freshDriver.close()
        }
        assertFavouriteSchema()
    }

    @Test
    fun freshDatabaseHasTheFavouriteTablesAndIndexes() {
        LevelADatabase.Schema.create(driver).value

        assertFavouriteSchema()
    }

    private fun assertFavouriteSchema() {
        val database = LevelADatabase(driver)
        assertTrue(database.favouriteQueries.selectAll().executeAsList().isEmpty())

        assertEquals(
            setOf("id", "kind", "name", "name_key", "portion_factor", "pinned_at_ms"),
            columnsOf(driver, "favourite"),
        )
        assertEquals(
            setOf(
                "favourite_id",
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
                "sugars_share",
            ),
            columnsOf(driver, "favourite_component"),
        )
        assertTrue(
            indexNamesOf(driver, "favourite").containsAll(
                setOf("favourite_kind_name_key", "favourite_pinned_at_ms"),
            ),
        )

        val invalidKindRejected = runCatching {
            driver.execute(
                null,
                "INSERT INTO favourite(id, kind, name, name_key, portion_factor, pinned_at_ms) " +
                    "VALUES ('bad', 'snack', 'Bad', 'bad', 1.0, 1)",
                0,
            )
        }.isFailure
        assertTrue(invalidKindRejected, "favourite.kind must be component or meal")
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
}
