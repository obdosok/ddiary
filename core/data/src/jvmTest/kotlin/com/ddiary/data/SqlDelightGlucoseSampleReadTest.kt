package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import java.util.Properties
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightGlucoseSampleReadTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun excludesManualImplausibleAndSoftDeletedRows() = runTest {
        insert(Row(id = "auto", source = "libre", mgDl = 101.0))
        insert(Row(id = "manual", source = "manual", mgDl = 102.0))
        insert(Row(id = "implausible", source = "libre", mgDl = 103.0, status = GlucosePlausibilityStatus.IMPLAUSIBLE))
        insert(Row(id = "deleted", source = "libre", mgDl = 104.0, deletedAtMs = 5_000))

        assertEquals(
            listOf(GlucoseSample(1_000, 7200, GlucoseValue.fromMgDl(101.0), GlucosePlausibilityStatus.OK)),
            read(0, 10_000),
        )
    }

    @Test
    fun keepsLoHiAndOutOfRangeWithStoredValueAndStatus() = runTest {
        insert(Row(id = "a", source = "libre", at = 1_000, mgDl = 40.0, status = GlucosePlausibilityStatus.LO))
        insert(Row(id = "b", source = "libre", at = 2_000, mgDl = 400.0, status = GlucosePlausibilityStatus.HI))
        insert(
            Row(id = "c", source = "libre", at = 3_000, mgDl = 55.5, status = GlucosePlausibilityStatus.OUT_OF_RANGE),
        )

        assertEquals(
            listOf(
                GlucoseSample(1_000, 7200, GlucoseValue.fromMgDl(40.0), GlucosePlausibilityStatus.LO),
                GlucoseSample(2_000, 7200, GlucoseValue.fromMgDl(400.0), GlucosePlausibilityStatus.HI),
                GlucoseSample(3_000, 7200, GlucoseValue.fromMgDl(55.5), GlucosePlausibilityStatus.OUT_OF_RANGE),
            ),
            read(0, 10_000),
        )
    }

    @Test
    fun windowIsHalfOpen() = runTest {
        insert(Row(id = "before", source = "libre", at = 999))
        insert(Row(id = "from", source = "libre", at = 1_000, mgDl = 101.0))
        insert(Row(id = "inside", source = "libre", at = 1_500, mgDl = 102.0))
        insert(Row(id = "to", source = "libre", at = 2_000, mgDl = 103.0))

        assertEquals(listOf(101.0, 102.0), read(1_000, 2_000).map { it.value.mgDl })
    }

    @Test
    fun ordersByEventTimeThenId() = runTest {
        insert(Row(id = "c", source = "libre", at = 3_000, mgDl = 3.0))
        insert(Row(id = "b", source = "libre", at = 1_000, mgDl = 2.0))
        insert(Row(id = "a", source = "libre", at = 1_000, mgDl = 1.0))

        assertEquals(listOf(1.0, 2.0, 3.0), read(0, 10_000).map { it.value.mgDl })
    }

    @Test
    fun carriesTheRowsOwnUtcOffset() = runTest {
        insert(Row(id = "a", source = "libre", at = 1_000, offsetSec = -18_000))
        insert(Row(id = "b", source = "libre", at = 2_000, offsetSec = 3_600))

        assertEquals(listOf(-18_000, 3_600), read(0, 10_000).map { it.utcOffsetSec })
    }

    private suspend fun read(from: Long, to: Long): List<GlucoseSample> =
        SqlDelightGlucoseRepository(database, UnconfinedTestDispatcher()).readAutomaticSamplesBetween(from, to)

    private data class Row(
        val id: String,
        val source: String = "libre",
        val at: Long = 1_000,
        val mgDl: Double = 126.0,
        val status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        val offsetSec: Int = 7200,
        val deletedAtMs: Long? = null,
    )

    private fun insert(row: Row) {
        database.glucoseReadingQueries.insert(
            id = row.id,
            timestamp_utc_ms = row.at,
            utc_offset_sec = row.offsetSec.toLong(),
            mg_dl = row.mgDl,
            plausibility_status = row.status.name,
            source = row.source,
            external_id = null,
            source_revision = null,
            source_channel = null,
            source_delta_mg_dl = null,
            source_trend = null,
            updated_at_ms = 1_700_000_001_000,
            deleted_at_ms = row.deletedAtMs,
            deleted_by = if (row.deletedAtMs != null) "user" else null,
        )
    }
}
