package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class InsulinDoseMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionTwoAddsInsulinDose() {
        LevelADatabase.Schema.migrate(driver, oldVersion = 2, newVersion = 3).value
        val database = LevelADatabase(driver)

        insertDose(database)

        assertEquals(listOf("id-1"), database.insulinDoseQueries.selectAllForAudit().executeAsList().map { it.id })
    }

    private fun insertDose(database: LevelADatabase) {
        database.insulinDoseQueries.insert(
            id = "id-1",
            insulin_id = "fiasp",
            dose_units = 4.0,
            timestamp_utc_ms = 1_700_000_000_000,
            utc_offset_sec = 7200,
            injection_site = "abdomen",
            injection_side = "LEFT",
            is_air_shot = 0,
            source = "manual",
            external_id = null,
            source_revision = null,
            updated_at_ms = 1_700_000_001_000,
            deleted_at_ms = null,
        )
    }
}
