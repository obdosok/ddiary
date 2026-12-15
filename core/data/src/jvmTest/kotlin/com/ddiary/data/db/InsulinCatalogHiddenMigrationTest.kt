package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class InsulinCatalogHiddenMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseBuiltInsAreVisible() {
        LevelADatabase.Schema.create(driver).value

        val rows = LevelADatabase(driver).insulinCatalogQueries.selectAll().executeAsList()

        assertEquals(10, rows.size)
        assertEquals(List(10) { 0L }, rows.map { it.is_hidden })
    }

    @Test
    fun migratingFromVersionSevenAddsHiddenDefaultingToZero() {
        driver.execute(null, V7_CATALOG_TABLE_SQL, 0)
        driver.execute(null, V7_BUILTIN_ROW_SQL, 0)
        driver.execute(null, V7_CUSTOM_ROW_SQL, 0)

        LevelADatabase.Schema.migrate(driver, oldVersion = 7, newVersion = 8).value

        val rows = LevelADatabase(driver).insulinCatalogQueries.selectAll().executeAsList()
        assertEquals(2, rows.size)
        assertEquals(0L, rows.single { it.id == "fiasp" }.is_hidden)
        val custom = rows.single { it.id == "custom-1" }
        assertEquals("Custom", custom.name)
        assertEquals("BOLUS", custom.category)
        assertEquals("~5 min", custom.onset)
        assertEquals(0L, custom.is_builtin)
        assertEquals(11L, custom.catalog_order)
        assertEquals(0L, custom.is_hidden)
    }

    private companion object {
        val V7_CATALOG_TABLE_SQL = """
            CREATE TABLE insulin_catalog (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                category TEXT NOT NULL,
                onset TEXT,
                peak TEXT,
                total_duration TEXT,
                is_builtin INTEGER NOT NULL,
                catalog_order INTEGER NOT NULL
            )
        """.trimIndent()

        val V7_BUILTIN_ROW_SQL = """
            INSERT INTO insulin_catalog(id, name, category, onset, peak, total_duration, is_builtin, catalog_order)
            VALUES ('fiasp', 'Fiasp', 'BOLUS', '~5 min', '30–90 min', '3–5 h', 1, 1)
        """.trimIndent()

        val V7_CUSTOM_ROW_SQL = """
            INSERT INTO insulin_catalog(id, name, category, onset, peak, total_duration, is_builtin, catalog_order)
            VALUES ('custom-1', 'Custom', 'BOLUS', '~5 min', NULL, NULL, 0, 11)
        """.trimIndent()
    }
}
