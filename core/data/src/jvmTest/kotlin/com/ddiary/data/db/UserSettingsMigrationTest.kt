package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserSettingsMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseSeedsTheSingleDefaultSettingsRow() {
        LevelADatabase.Schema.create(driver).value

        assertDefaultSettingsRow()
    }

    @Test
    fun migratingFromVersionFourAddsTheDefaultSettingsRow() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 4, newVersion = 5).value

        assertDefaultSettingsRow()
    }

    private fun assertDefaultSettingsRow() {
        val database = LevelADatabase(driver)
        assertEquals("MG_DL", database.userSettingsQueries.selectDisplayUnit().executeAsOne())
        var rows = 0
        driver.executeQuery(
            identifier = null,
            sql = "SELECT id, default_injection_site FROM user_settings",
            mapper = { cursor ->
                while (cursor.next().value) {
                    rows++
                    assertEquals(1L, cursor.getLong(0))
                    assertNull(cursor.getString(1))
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        assertEquals(1, rows)
    }
}
