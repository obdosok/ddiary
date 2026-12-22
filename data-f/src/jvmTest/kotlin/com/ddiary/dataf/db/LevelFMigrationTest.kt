package com.ddiary.dataf.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LevelFMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties())

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun migratingFromVersionTwoKeepsExistingRowsAndAddsTheModelTables() {
        LevelFDatabase.Schema.create(driver).value
        driver.execute(null, "DROP TABLE model_profile", 0)
        driver.execute(null, "DROP TABLE manual_insulin_timing", 0)
        seedVersionTwoRows()

        LevelFDatabase.Schema.migrate(driver, oldVersion = 2, newVersion = 4).value

        val database = LevelFDatabase(driver)
        assertEquals("SER1", database.sensorSessionQueries.selectBySerial("SER1").executeAsOne().serial)
        assertEquals(1, count("sensor_reading"))
        assertEquals(1, count("calibration_check"))
        assertEquals(0, count("model_profile"))
        assertEquals(0, count("manual_insulin_timing"))
        database.modelProfileQueries.ensureRow(1)
        database.manualInsulinTimingQueries.upsert("novorapid", 75.0, 300.0, 1)
        assertEquals(1, database.manualInsulinTimingQueries.selectAll().executeAsList().size)
    }

    @Test
    fun migratingFromVersionThreeGivesTheSameModelProfileColumnsAsAFreshSchema() {
        LevelFDatabase.Schema.create(driver).value
        val freshColumns = modelProfileColumns()
        driver.execute(null, "DROP TABLE model_profile", 0)
        driver.execute(null, VERSION_THREE_MODEL_PROFILE, 0)
        driver.execute(
            null,
            "INSERT INTO model_profile(id, body_weight_kg, manual_isf_mg_dl_per_u, updated_at_ms) " +
                "VALUES (1, 70.0, 40.0, 5)",
            0,
        )

        LevelFDatabase.Schema.migrate(driver, oldVersion = 3, newVersion = 4).value

        assertEquals(freshColumns, modelProfileColumns())
        assertTrue("manual_pool_kcal_per_hour" in freshColumns.map { it.first })
        val profile = LevelFDatabase(driver).modelProfileQueries.select().executeAsOne()
        assertEquals(70.0, profile.body_weight_kg)
        assertEquals(40.0, profile.manual_isf_mg_dl_per_u)
        assertEquals(null, profile.manual_pool_kcal_per_hour)
        assertEquals(null, profile.manual_liquid_kcal_per_hour)
        assertEquals(null, profile.manual_solid_lag_minutes)
    }

    @Test
    fun emptyingCoefficientChecksRejectOutOfDomainValues() {
        LevelFDatabase.Schema.create(driver).value
        val queries = LevelFDatabase(driver).modelProfileQueries
        queries.ensureRow(1)

        assertTrue(runCatching { queries.setManualPoolKcalPerHour(0.0, 2) }.isFailure)
        assertTrue(runCatching { queries.setManualLiquidKcalPerHour(-1.0, 2) }.isFailure)
        assertTrue(runCatching { queries.setManualSolidLagMinutes(-0.1, 2) }.isFailure)
        queries.setManualSolidLagMinutes(0.0, 2)
    }

    @Test
    fun tableChecksRejectInvalidRows() {
        LevelFDatabase.Schema.create(driver).value
        val database = LevelFDatabase(driver)

        database.modelProfileQueries.ensureRow(1)
        val badWeight = runCatching { database.modelProfileQueries.setBodyWeight(10.0, 2) }.isFailure
        val badTiming = runCatching { database.manualInsulinTimingQueries.upsert("a", 100.0, 200.0, 1) }.isFailure

        assertTrue(badWeight, "body_weight_kg must be within 20..300")
        assertTrue(badTiming, "peak_minutes must be below half of duration_minutes")
    }

    /** Column name, type and nullability in table order. */
    private fun modelProfileColumns(): List<Triple<String, String, Long>> =
        driver.executeQuery(
            null,
            "PRAGMA table_info(model_profile)",
            { cursor ->
                val columns = mutableListOf<Triple<String, String, Long>>()
                while (cursor.next().value) {
                    columns += Triple(
                        cursor.getString(1).orEmpty(),
                        cursor.getString(2).orEmpty(),
                        cursor.getLong(3) ?: 0L,
                    )
                }
                app.cash.sqldelight.db.QueryResult.Value(columns)
            },
            0,
        ).value

    private fun seedVersionTwoRows() {
        driver.execute(
            null,
            "INSERT INTO sensor_session(id, serial, family, started_at_ms, ended_at_ms, state, utc_offset_sec, " +
                "updated_at_ms) VALUES ('s1', 'SER1', 'libre2', 0, NULL, 'active', 0, 0)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO sensor_reading(session_id, sensor_minute, timestamp_utc_ms, utc_offset_sec, factory_mg_dl, " +
                "origin, updated_at_ms) VALUES ('s1', 1, 60000, 0, 100.5, 'ble', 0)",
            0,
        )
        driver.execute(
            null,
            "INSERT INTO calibration_check(glucose_record_id, session_id, checked_at_ms, meter_mg_dl, verdict, " +
                "excluded, method_version, updated_at_ms) VALUES ('r1', 's1', 1000, 100.0, 'pending', 0, 1, 0)",
            0,
        )
    }

    private fun count(table: String): Long =
        driver.executeQuery(
            null,
            "SELECT COUNT(*) FROM $table",
            { cursor ->
                cursor.next()
                app.cash.sqldelight.db.QueryResult.Value(cursor.getLong(0))
            },
            0,
        ).value ?: 0L

    private companion object {
        const val VERSION_THREE_MODEL_PROFILE = "CREATE TABLE model_profile (" +
            "id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1), " +
            "body_weight_kg REAL CHECK (body_weight_kg IS NULL OR (body_weight_kg >= 20 AND body_weight_kg <= 300)), " +
            "manual_isf_mg_dl_per_u REAL CHECK (manual_isf_mg_dl_per_u IS NULL OR manual_isf_mg_dl_per_u > 0), " +
            "manual_carb_factor_mg_dl_per_g REAL CHECK (manual_carb_factor_mg_dl_per_g IS NULL OR " +
            "manual_carb_factor_mg_dl_per_g > 0), " +
            "updated_at_ms INTEGER NOT NULL)"
    }
}
