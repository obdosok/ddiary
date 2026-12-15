package com.ddiary.data.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserSettingsMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseSeedsTheSingleDefaultSettingsRow() {
        LevelADatabase.Schema.create(driver).value

        assertSettingsRow(displayUnit = "mg_dl", defaultSite = null)
    }

    @Test
    fun migratingFromVersionFourAddsTheDefaultSettingsRow() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 4, newVersion = 7).value

        assertSettingsRow(displayUnit = "mg_dl", defaultSite = null)
    }

    @Test
    fun migratingFromVersionSixTranslatesMmolLToItsStorageCode() {
        migrateToVersionSix(displayUnit = "MMOL_L", defaultSite = "arm-left")

        LevelADatabase.Schema.migrate(driver, oldVersion = 6, newVersion = 7).value

        assertSettingsRow(displayUnit = "mmol_l", defaultSite = "arm-left")
    }

    @Test
    fun migratingFromVersionSixTranslatesMgDlToItsStorageCode() {
        migrateToVersionSix(displayUnit = "MG_DL", defaultSite = null)

        LevelADatabase.Schema.migrate(driver, oldVersion = 6, newVersion = 7).value

        assertSettingsRow(displayUnit = "mg_dl", defaultSite = null)
    }

    @Test
    fun migratingFromVersionSixTranslatesAnyOtherStoredValueToMgDl() {
        migrateToVersionSix(displayUnit = "unexpected", defaultSite = null)

        LevelADatabase.Schema.migrate(driver, oldVersion = 6, newVersion = 7).value

        assertSettingsRow(displayUnit = "mg_dl", defaultSite = null)
    }

    @Test
    fun migratedTableRejectsAnUnknownDisplayUnit() {
        migrateToVersionSix(displayUnit = "MG_DL", defaultSite = null)
        LevelADatabase.Schema.migrate(driver, oldVersion = 6, newVersion = 7).value

        val rejected = runCatching {
            driver.execute(null, "UPDATE user_settings SET display_unit = 'unknown' WHERE id = 1", 0)
        }.isFailure

        assertTrue(rejected, "display_unit must be one of the stable storage codes")
    }

    private fun migrateToVersionSix(displayUnit: String, defaultSite: String?) {
        LevelADatabase.Schema.migrate(driver, oldVersion = 4, newVersion = 6).value
        driver.execute(
            identifier = null,
            sql = "UPDATE user_settings SET display_unit = ?, default_injection_site = ? WHERE id = 1",
            parameters = 2,
        ) {
            bindString(0, displayUnit)
            bindString(1, defaultSite)
        }
    }

    private fun assertSettingsRow(displayUnit: String, defaultSite: String?) {
        val database = LevelADatabase(driver)
        assertEquals(displayUnit, database.userSettingsQueries.selectDisplayUnit().executeAsOne())
        var rows = 0
        driver.executeQuery(
            identifier = null,
            sql = "SELECT id, default_injection_site FROM user_settings",
            mapper = { cursor ->
                while (cursor.next().value) {
                    rows++
                    assertEquals(1L, cursor.getLong(0))
                    if (defaultSite == null) {
                        assertNull(cursor.getString(1))
                    } else {
                        assertEquals(defaultSite, cursor.getString(1))
                    }
                }
                QueryResult.Unit
            },
            parameters = 0,
        ).value
        assertEquals(1, rows)
    }
}
