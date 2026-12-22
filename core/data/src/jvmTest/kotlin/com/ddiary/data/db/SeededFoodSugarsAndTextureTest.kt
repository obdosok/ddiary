package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SeededFoodSugarsAndTextureTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshSchemaFillsSugarsShareTextureAndSourceForEverySeededRow() {
        LevelADatabase.Schema.create(driver).value

        assertExpectedRows(LevelADatabase(driver).foodDefaultQueries.selectAll().executeAsList())
    }

    @Test
    fun migratingFromSchemaTwentyFillsTheSameRows() {
        LevelADatabase.Schema.create(driver).value
        // Schema 20 holds the six rows as migration 19 left them: no sugars share, no texture,
        // and the rice row cites the wrong FDC id.
        resetToSchemaTwenty(driver)

        LevelADatabase.Schema.migrate(driver, oldVersion = 20, newVersion = LevelADatabase.Schema.version).value

        assertExpectedRows(LevelADatabase(driver).foodDefaultQueries.selectAll().executeAsList())
    }

    @Test
    fun freshSchemaAndMigrationGiveIdenticalRows() {
        LevelADatabase.Schema.create(driver).value
        val fresh = LevelADatabase(driver).foodDefaultQueries.selectAll().executeAsList()

        val migratedDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        val migrated = try {
            LevelADatabase.Schema.create(migratedDriver).value
            resetToSchemaTwenty(migratedDriver)
            LevelADatabase.Schema.migrate(
                migratedDriver,
                oldVersion = 20,
                newVersion = LevelADatabase.Schema.version,
            ).value
            LevelADatabase(migratedDriver).foodDefaultQueries.selectAll().executeAsList()
        } finally {
            migratedDriver.close()
        }

        assertEquals(fresh, migrated)
    }

    private fun assertExpectedRows(rows: List<Food_default>) {
        assertEquals(EXPECTED.keys, rows.map { it.id }.toSet())
        for (row in rows) {
            val expected = EXPECTED.getValue(row.id)
            assertEquals(expected.source, row.source, "source of ${row.id}")
            assertEquals(expected.texture, row.texture, "texture of ${row.id}")
            val share = expected.sugarsShare
            if (share == null) {
                assertNull(row.sugars_share, "sugars_share of ${row.id}")
            } else {
                assertEquals(share, row.sugars_share ?: error("no sugars_share for ${row.id}"), SHARE_TOLERANCE)
            }
        }
    }

    // Schema 20: migration 19 added the column and seeded nothing; the rice row cited FDC ID 169756.
    private fun resetToSchemaTwenty(target: JdbcSqliteDriver) {
        target.execute(null, "DROP TABLE sleep_stage", 0)
        target.execute(null, "DROP TABLE sleep_session", 0)
        target.execute(null, "UPDATE food_default SET sugars_share = NULL, texture = NULL", 0)
        target.execute(null, "UPDATE food_default SET source = '$RICE_SOURCE_BEFORE' WHERE id = 'white_rice'", 0)
    }

    private data class Expected(val sugarsShare: Double?, val texture: String?, val source: String)

    private companion object {
        const val SHARE_TOLERANCE = 1e-9
        const val RICE_SOURCE_BEFORE = "USDA FoodData Central SR Legacy, FDC ID 169756"

        val EXPECTED = mapOf(
            "egg" to Expected(0.5139, null, "USDA FoodData Central SR Legacy, FDC ID 171287"),
            "rye_bread" to Expected(0.0797, "solid", "USDA FoodData Central SR Legacy, FDC ID 172684"),
            "banana" to Expected(0.5355, "soft", "USDA FoodData Central SR Legacy, FDC ID 173944"),
            "apple" to Expected(0.7524, "solid", "USDA FoodData Central SR Legacy, FDC ID 171688"),
            "chicken_breast" to Expected(null, "solid", "USDA FoodData Central SR Legacy, FDC ID 171477"),
            "white_rice" to Expected(0.0018, "soft", "USDA FoodData Central SR Legacy, FDC ID 169757"),
        )
    }
}
