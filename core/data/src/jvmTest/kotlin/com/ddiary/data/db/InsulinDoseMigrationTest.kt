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
        driver.execute(null, V2_GLUCOSE_TABLE_SQL, 0)
        driver.execute(null, V2_INSULIN_CATALOG_TABLE_SQL, 0)
        LevelADatabase.Schema.migrate(driver, oldVersion = 2, newVersion = LevelADatabase.Schema.version).value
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

    private companion object {
        val V2_GLUCOSE_TABLE_SQL = """
            CREATE TABLE glucose_reading (
                id TEXT PRIMARY KEY NOT NULL,
                timestamp_utc_ms INTEGER NOT NULL,
                utc_offset_sec INTEGER NOT NULL,
                mg_dl REAL NOT NULL,
                plausibility_status TEXT NOT NULL,
                source TEXT NOT NULL,
                external_id TEXT,
                source_revision INTEGER,
                updated_at_ms INTEGER NOT NULL,
                deleted_at_ms INTEGER
            )
        """.trimIndent()

        val V2_INSULIN_CATALOG_TABLE_SQL = """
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
    }
}
