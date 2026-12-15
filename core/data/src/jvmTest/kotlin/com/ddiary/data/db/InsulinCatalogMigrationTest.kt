package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class InsulinCatalogMigrationTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun freshDatabaseSeedsTheTenBuiltInInsulins() {
        createFreshDatabase(driver)

        assertBuiltInCatalog(LevelADatabase(driver))
    }

    @Test
    fun migratingFromVersionOneAddsTheTenBuiltInInsulins() {
        driver.execute(null, V1_GLUCOSE_TABLE_SQL, 0)
        driver.execute(null, V1_GLUCOSE_INDEX_SQL, 0)

        LevelADatabase.Schema.migrate(driver, oldVersion = 1, newVersion = 8).value

        assertBuiltInCatalog(LevelADatabase(driver))
    }

    private fun createFreshDatabase(target: JdbcSqliteDriver) {
        LevelADatabase.Schema.create(target).value
    }

    private fun assertBuiltInCatalog(database: LevelADatabase) {
        val rows = database.insulinCatalogQueries.selectAll().executeAsList()

        assertEquals(EXPECTED_ROWS, rows.map { row ->
            ExpectedRow(
                name = row.name,
                category = row.category,
                onset = row.onset,
                peak = row.peak,
                totalDuration = row.total_duration,
                isBuiltIn = row.is_builtin == 1L,
            )
        })
        assertEquals((1L..10L).toList(), rows.map { it.catalog_order })
    }

    private data class ExpectedRow(
        val name: String,
        val category: String,
        val onset: String?,
        val peak: String?,
        val totalDuration: String?,
        val isBuiltIn: Boolean,
    )

    private companion object {
        // Expected values copied verbatim from docs/spec.md section 5.2.
        val EXPECTED_ROWS = listOf(
            ExpectedRow("Fiasp", "BOLUS", "~5 min", "30–90 min", "3–5 h", true),
            ExpectedRow("Lyumjev", "BOLUS", "~5–10 min", "60–180 min", "3–5 h", true),
            ExpectedRow("NovoRapid", "BOLUS", "10–20 min", "60–180 min", "3–5 h", true),
            ExpectedRow("Humalog", "BOLUS", "10–20 min", "30–120 min", "2–5 h", true),
            ExpectedRow("Apidra", "BOLUS", "10–20 min", "60–90 min", "3–5 h", true),
            ExpectedRow("Lantus", "BASAL", null, null, null, true),
            ExpectedRow("Toujeo", "BASAL", null, null, null, true),
            ExpectedRow("Tresiba", "BASAL", null, null, null, true),
            ExpectedRow("Protaphane", "BASAL", null, null, null, true),
            ExpectedRow("Levemir", "BASAL", null, null, null, true),
        )

        val V1_GLUCOSE_TABLE_SQL = """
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

        val V1_GLUCOSE_INDEX_SQL = """
            CREATE UNIQUE INDEX glucose_reading_source_external_id
            ON glucose_reading(source, external_id)
            WHERE external_id IS NOT NULL
        """.trimIndent()
    }
}
