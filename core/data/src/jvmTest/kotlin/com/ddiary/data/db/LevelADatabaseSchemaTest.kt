package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertEquals

/** Spike check for T03.1: SQLDelight 2.4.1 codegen, schema creation, and an in-memory JVM query. */
class LevelADatabaseSchemaTest {
    @Test
    fun createsSchemaAndRoundTripsAReading() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
        try {
            val database = LevelADatabase(driver)
            database.glucoseReadingQueries.insert(
                id = "id-1",
                timestamp_utc_ms = 1_700_000_000_000,
                utc_offset_sec = 7200,
                mg_dl = 126.0,
                plausibility_status = "OK",
                source = "manual",
                external_id = null,
                source_revision = null,
                updated_at_ms = 1_700_000_001_000,
                deleted_at_ms = null,
            )

            val rows = database.glucoseReadingQueries.selectAll().executeAsList()

            assertEquals(1, rows.size)
            assertEquals(126.0, rows.single().mg_dl)
        } finally {
            driver.close()
        }
    }
}
