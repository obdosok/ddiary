package com.ddiary.data.db

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LevelADatabaseSchemaTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)
    private val queries = database.glucoseReadingQueries

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun schemaVersionMatchesMigrations() {
        assertEquals(22, LevelADatabase.Schema.version)
    }

    @Test
    fun storesAllStreamReadyColumns() {
        insertReading(
            NewReading(
                externalId = "ext-1",
                sourceRevision = 3,
                sourceChannel = "libre_ble",
                sourceDeltaMgDl = 4.5,
                sourceTrend = "Flat",
                deletedAtMs = 5_000,
                deletedBy = "user",
            ),
        )

        val row = queries.selectAllForAudit().executeAsList().single()

        assertEquals("id-1", row.id)
        assertEquals(1_700_000_000_000, row.timestamp_utc_ms)
        assertEquals(7200, row.utc_offset_sec)
        assertEquals(126.0, row.mg_dl)
        assertEquals("OK", row.plausibility_status)
        assertEquals("manual", row.source)
        assertEquals("ext-1", row.external_id)
        assertEquals(3, row.source_revision)
        assertEquals("libre_ble", row.source_channel)
        assertEquals(4.5, row.source_delta_mg_dl)
        assertEquals("Flat", row.source_trend)
        assertEquals(1_700_000_001_000, row.updated_at_ms)
        assertEquals(5_000, row.deleted_at_ms)
        assertEquals("user", row.deleted_by)
    }

    @Test
    fun storesNullProvenanceAndSoftDeleteColumnsForAManualReading() {
        insertReading()

        val row = queries.selectAllForAudit().executeAsList().single()

        assertNull(row.external_id)
        assertNull(row.source_revision)
        assertNull(row.deleted_at_ms)
    }

    @Test
    fun storesEveryPlausibilityStatusText() {
        listOf("OK", "OUT_OF_RANGE", "IMPLAUSIBLE", "LO", "HI").forEachIndexed { index, status ->
            insertReading(NewReading(id = "id-$index", status = status))
        }

        val statuses = queries.selectAllForAudit().executeAsList().map { it.plausibility_status }.toSet()

        assertEquals(setOf("OK", "OUT_OF_RANGE", "IMPLAUSIBLE", "LO", "HI"), statuses)
    }

    @Test
    fun rejectsDuplicateSourceAndExternalId() {
        insertReading(NewReading(externalId = "ext-1"))

        val duplicateRejected = runCatching {
            insertReading(NewReading(id = "id-2", externalId = "ext-1"))
        }.isFailure

        assertTrue(duplicateRejected, "A duplicate (source, external_id) must be rejected")
        assertEquals(1, queries.selectAllForAudit().executeAsList().size)
    }

    @Test
    fun allowsSeveralRowsWithoutExternalId() {
        insertReading(NewReading(id = "id-1"))
        insertReading(NewReading(id = "id-2"))

        assertEquals(2, queries.selectAllForAudit().executeAsList().size)
    }

    @Test
    fun allowsTheSameExternalIdFromDifferentSources() {
        insertReading(NewReading(id = "id-1", source = "manual", externalId = "ext-1"))
        insertReading(NewReading(id = "id-2", source = "xdrip", externalId = "ext-1"))

        assertEquals(2, queries.selectAllForAudit().executeAsList().size)
    }

    private data class NewReading(
        val id: String = "id-1",
        val status: String = "OK",
        val source: String = "manual",
        val externalId: String? = null,
        val sourceRevision: Long? = null,
        val sourceChannel: String? = null,
        val sourceDeltaMgDl: Double? = null,
        val sourceTrend: String? = null,
        val deletedAtMs: Long? = null,
        val deletedBy: String? = null,
    )

    private fun insertReading(reading: NewReading = NewReading()) {
        queries.insert(
            id = reading.id,
            timestamp_utc_ms = 1_700_000_000_000,
            utc_offset_sec = 7200,
            mg_dl = 126.0,
            plausibility_status = reading.status,
            source = reading.source,
            external_id = reading.externalId,
            source_revision = reading.sourceRevision,
            source_channel = reading.sourceChannel,
            source_delta_mg_dl = reading.sourceDeltaMgDl,
            source_trend = reading.sourceTrend,
            updated_at_ms = 1_700_000_001_000,
            deleted_at_ms = reading.deletedAtMs,
            deleted_by = reading.deletedBy,
        )
    }
}
