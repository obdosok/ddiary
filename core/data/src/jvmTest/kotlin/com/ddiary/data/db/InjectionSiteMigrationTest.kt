package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InjectionSiteMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseHasAnEmptyInjectionSiteTable() {
        LevelADatabase.Schema.create(driver).value

        assertInjectionSiteTableWorks()
    }

    @Test
    fun migratingFromVersionEightAddsTheTableAndKeepsExistingSettings() {
        driver.execute(null, V8_USER_SETTINGS_SQL, 0)
        driver.execute(
            null,
            "INSERT INTO user_settings(id, display_unit, default_injection_site) " +
                "VALUES (1, 'mmol_l', 'abdomen')",
            0,
        )

        LevelADatabase.Schema.migrate(driver, oldVersion = 8, newVersion = 9).value

        val database = LevelADatabase(driver)
        assertEquals("mmol_l", database.userSettingsQueries.selectDisplayUnit().executeAsOne())
        assertEquals(
            "abdomen",
            database.userSettingsQueries.selectDefaultInjectionSite().executeAsOne().default_injection_site,
        )
        assertInjectionSiteTableWorks()
    }

    private fun assertInjectionSiteTableWorks() {
        val database = LevelADatabase(driver)
        assertTrue(database.injectionSiteQueries.selectAll().executeAsList().isEmpty())

        database.injectionSiteQueries.insertCustom(
            id = "site-1",
            name = "Abdomen, lipodystrophy zone",
        )
        val row = database.injectionSiteQueries.selectAll().executeAsList().single()
        assertEquals("site-1", row.id)
        assertEquals("Abdomen, lipodystrophy zone", row.name)
        assertEquals(0L, row.is_hidden)
        assertEquals(1L, row.site_order)

        val rejected = runCatching {
            driver.execute(
                null,
                "INSERT INTO injection_site(id, name, is_hidden, site_order) VALUES ('site-2', 'Bad', 2, 2)",
                0,
            )
        }.isFailure
        assertTrue(rejected, "is_hidden must be 0 or 1")
    }

    private companion object {
        val V8_USER_SETTINGS_SQL = """
            CREATE TABLE user_settings (
                id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1),
                display_unit TEXT NOT NULL DEFAULT 'mg_dl' CHECK (display_unit IN ('mg_dl', 'mmol_l')),
                default_injection_site TEXT
            )
        """.trimIndent()
    }
}
