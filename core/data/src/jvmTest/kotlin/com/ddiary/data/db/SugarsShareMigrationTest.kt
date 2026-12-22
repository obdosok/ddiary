package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SugarsShareMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionNineteenKeepsRowsAndReadsEveryExistingSugarsShareAsNull() {
        LevelADatabase.Schema.create(driver).value
        for (table in listOf("food_default", "meal_component", "favourite_component")) {
            driver.execute(null, "ALTER TABLE $table DROP COLUMN sugars_share", 0)
        }
        driver.execute(
            null,
            "INSERT INTO meal_component(meal_id, component_order, name, unit_code, quantity, carbs_g, protein_g, " +
                "fat_g) VALUES ('m1', 0, 'Oats', 'g', 40.0, 0.6, 0.1, 0.07)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO favourite_component(favourite_id, component_order, name, unit_code, quantity, carbs_g, " +
                "protein_g, fat_g) VALUES ('f1', 0, 'Oats', 'g', 40.0, 0.6, 0.1, 0.07)",
            0,
        )

        LevelADatabase.Schema.migrate(driver, oldVersion = 19, newVersion = 20).value

        val database = LevelADatabase(driver)
        assertNull(database.mealQueries.selectComponentsByMealId("m1").executeAsList().single().sugars_share)
        assertNull(database.favouriteQueries.selectComponentsByFavouriteId("f1").executeAsList().single().sugars_share)
        val foods = database.foodDefaultQueries.selectAll().executeAsList()
        assertEquals(6, foods.size)
        assertEquals(emptyList(), foods.filter { it.sugars_share != null })
        for (table in listOf("food_default", "meal_component", "favourite_component")) {
            assertEquals(columnsOf(table), freshColumnsOf(table), table)
        }
    }

    private fun freshColumnsOf(table: String): List<String> {
        val fresh = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        return try {
            LevelADatabase.Schema.create(fresh).value
            columnsIn(fresh, table)
        } finally {
            fresh.close()
        }
    }

    private fun columnsOf(table: String): List<String> = columnsIn(driver, table)

    private fun columnsIn(target: JdbcSqliteDriver, table: String): List<String> {
        val columns = mutableListOf<String>()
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
}
