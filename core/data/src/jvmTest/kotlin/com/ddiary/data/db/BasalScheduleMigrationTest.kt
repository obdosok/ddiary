package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BasalScheduleMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseHasAnEmptyBasalScheduleTable() {
        LevelADatabase.Schema.create(driver).value

        assertBasalScheduleTable()
    }

    @Test
    fun migratingFromVersionFiveAddsTheBasalScheduleTable() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 5, newVersion = 6).value

        assertBasalScheduleTable()
    }

    private fun assertBasalScheduleTable() {
        val database = LevelADatabase(driver)
        assertTrue(database.basalScheduleQueries.selectAll().executeAsList().isEmpty())

        database.basalScheduleQueries.insertDose(
            dose_index = 0,
            local_minute_of_day = 900,
            standard_dose_units = 13.75,
            insulin_id = "tresiba",
        )
        val row = database.basalScheduleQueries.selectAll().executeAsList().single()
        assertEquals(0L, row.dose_index)
        assertEquals(900L, row.local_minute_of_day)
        assertEquals(13.75, row.standard_dose_units)
        assertEquals("tresiba", row.insulin_id)

        val rejectedIndex = runCatching {
            database.basalScheduleQueries.insertDose(2, 900, 13.75, "tresiba")
        }.isFailure
        val rejectedMinute = runCatching {
            database.basalScheduleQueries.insertDose(1, 1_440, 13.75, "tresiba")
        }.isFailure
        val rejectedZeroDose = runCatching {
            database.basalScheduleQueries.insertDose(1, 900, 0.0, "tresiba")
        }.isFailure
        assertTrue(rejectedIndex, "dose_index must be 0 or 1")
        assertTrue(rejectedMinute, "local_minute_of_day must be within 0..1439")
        assertTrue(rejectedZeroDose, "standard_dose_units must be greater than 0")
    }
}
