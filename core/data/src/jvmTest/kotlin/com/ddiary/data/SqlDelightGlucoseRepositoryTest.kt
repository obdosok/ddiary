package com.ddiary.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.ddiary.data.db.LevelADatabase
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.HistorySearchFilter
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import java.util.Properties
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SqlDelightGlucoseRepositoryTest {
    private val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY, Properties(), LevelADatabase.Schema)
    private val database = LevelADatabase(driver)

    @AfterTest
    fun closeDriver() {
        driver.close()
    }

    @Test
    fun savesAndReadsBackAllFields() = runTest {
        val repository = repository()

        repository.save(
            TestReading(
                id = "id-1",
                status = GlucosePlausibilityStatus.OUT_OF_RANGE,
                source = SourceId.XDRIP,
                externalId = "ext-1",
            ).toReading(),
        )

        val stored = repository.observeReadings().first().single()
        assertEquals("id-1", stored.id)
        assertEquals(126.0, stored.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, stored.status)
        assertEquals(1_700_000_000_000, stored.eventTime.utcEpochMs)
        assertEquals(7200, stored.eventTime.utcOffsetSeconds)
        assertEquals(SourceId.XDRIP, stored.source)
        assertEquals("ext-1", stored.externalId)
        assertEquals(1_700_000_001_000, stored.updatedAtMs)
    }

    @Test
    fun observeReadingsOrdersByEventTimeThenId() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "c", utcEpochMs = 3_000).toReading())
        repository.save(TestReading(id = "b", utcEpochMs = 1_000).toReading())
        repository.save(TestReading(id = "a", utcEpochMs = 1_000).toReading())

        val ordered = repository.observeReadings().first().map { it.id to it.eventTime.utcEpochMs }

        assertEquals(listOf("a" to 1_000L, "b" to 1_000L, "c" to 3_000L), ordered)
    }

    @Test
    fun observeReadingsExcludesImplausibleButAuditKeepsIt() = runTest {
        val repository = repository()
        insertRaw(id = "ok", status = GlucosePlausibilityStatus.OK)
        insertRaw(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE)

        assertEquals(listOf("ok"), repository.observeReadings().first().map { it.id })
        assertEquals(
            listOf("implausible", "ok"),
            repository.observeAuditReadings().first().map { it.id },
        )
    }

    @Test
    fun observeReadingsKeepsLoAndHiVisible() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "hi", status = GlucosePlausibilityStatus.HI).toReading())
        repository.save(TestReading(id = "lo", status = GlucosePlausibilityStatus.LO).toReading())
        repository.save(TestReading(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE).toReading())

        assertEquals(listOf("hi", "lo"), repository.observeReadings().first().map { it.id })
    }

    @Test
    fun observeReadingsExcludesSoftDeletedButAuditKeepsIt() = runTest {
        val repository = repository()
        insertRaw(id = "active", status = GlucosePlausibilityStatus.OK)
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, deletedAtMs = 5_000)

        assertEquals(listOf("active"), repository.observeReadings().first().map { it.id })
        assertEquals(listOf("active", "deleted"), repository.observeAuditReadings().first().map { it.id })
    }

    @Test
    fun observeReadingsEmitsTheSavedReadingAfterAWrite() = runTest {
        val repository = repository()
        val emissions = mutableListOf<List<GlucoseReading>>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeReadings().take(2).toList(emissions)
        }

        repository.save(TestReading(id = "id-1").toReading())
        collector.join()

        assertEquals(2, emissions.size)
        assertEquals(listOf("id-1"), emissions.last().map { it.id })
    }

    @Test
    fun observeReadingsFromIncludesFromAndLaterRowsAndExcludesHiddenRows() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "before", utcEpochMs = 999).toReading())
        repository.save(TestReading(id = "b", utcEpochMs = 1_999).toReading())
        repository.save(TestReading(id = "a", utcEpochMs = 1_999).toReading())
        repository.save(TestReading(id = "from", utcEpochMs = 1_000).toReading())
        repository.save(TestReading(id = "later", utcEpochMs = 2_000).toReading())
        repository.save(
            TestReading(
                id = "implausible",
                utcEpochMs = 1_500,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
            ).toReading(),
        )
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 1_600, deletedAtMs = 5_000)

        val rows = repository.observeReadingsFrom(fromUtcEpochMs = 1_000).first()

        assertEquals(listOf("from", "a", "b", "later"), rows.map { it.id })
    }

    @Test
    fun observeManualReadingsFromKeepsOnlyVisibleManualRowsFromTheBound() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "manual-before", utcEpochMs = 999, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "manual-b", utcEpochMs = 1_500, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "manual-a", utcEpochMs = 1_500, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "manual-from", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "cgm", utcEpochMs = 1_200, source = SourceId.CGM_DIRECT).toReading())
        repository.save(
            TestReading(id = "companion", utcEpochMs = 1_300, source = SourceId.LOCAL_COMPANION).toReading(),
        )
        repository.save(
            TestReading(
                id = "implausible",
                utcEpochMs = 1_600,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
                source = SourceId.MANUAL,
            ).toReading(),
        )
        insertRaw(
            id = "deleted",
            status = GlucosePlausibilityStatus.OK,
            deletedAtMs = 5_000,
            source = "manual",
            timestampUtcMs = 1_700,
        )

        val rows = repository.observeManualReadingsFrom(1_000).first()

        assertEquals(listOf("manual-from", "manual-a", "manual-b"), rows.map { it.id })
    }

    @Test
    fun observeReadingsFromEmitsAfterAWrite() = runTest {
        val repository = repository()
        val emissions = mutableListOf<List<GlucoseReading>>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeReadingsFrom(1_000).take(2).toList(emissions)
        }

        repository.save(TestReading(id = "id-1", utcEpochMs = 1_500).toReading())
        collector.join()

        assertEquals(2, emissions.size)
        assertEquals(listOf("id-1"), emissions.last().map { it.id })
    }

    @Test
    fun observeLatestReadingReturnsNewestStandardVisibleOfAnySourceByTimeThenId() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "older", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "a-tie", utcEpochMs = 2_000, source = SourceId.CGM_DIRECT).toReading())
        repository.save(TestReading(id = "b-tie", utcEpochMs = 2_000, source = SourceId.MANUAL).toReading())
        repository.save(
            TestReading(id = "implausible", utcEpochMs = 3_000, status = GlucosePlausibilityStatus.IMPLAUSIBLE)
                .toReading(),
        )
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 4_000, deletedAtMs = 5_000)

        val latest = repository.observeLatestReading().first()

        assertEquals("b-tie", latest?.id)
        assertEquals(GlucosePlausibilityStatus.OK, latest?.status)
    }

    @Test
    fun observeLatestReadingIsNullWithoutAVisibleReadingAndKeepsLoAndHi() = runTest {
        val repository = repository()
        insertRaw(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE, timestampUtcMs = 1_000)
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 2_000, deletedAtMs = 5_000)

        assertNull(repository.observeLatestReading().first())

        repository.save(TestReading(id = "hi", status = GlucosePlausibilityStatus.HI, utcEpochMs = 3_000).toReading())
        repository.save(TestReading(id = "lo", status = GlucosePlausibilityStatus.LO, utcEpochMs = 3_000).toReading())
        assertEquals("lo", repository.observeLatestReading().first()?.id)
    }

    @Test
    fun observeLatestManualReadingsAppliesLimitDescendingOrderAndHidesNonManualAndHiddenRows() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "m-old", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "m-tie-a", utcEpochMs = 2_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "m-tie-b", utcEpochMs = 2_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "cgm", utcEpochMs = 5_000, source = SourceId.CGM_DIRECT).toReading())
        repository.save(
            TestReading(
                id = "m-implausible",
                utcEpochMs = 6_000,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
                source = SourceId.MANUAL,
            ).toReading(),
        )
        insertRaw(
            id = "m-deleted",
            status = GlucosePlausibilityStatus.OK,
            deletedAtMs = 5_000,
            source = "manual",
            timestampUtcMs = 7_000,
        )

        assertEquals(
            listOf("m-tie-b", "m-tie-a"),
            repository.observeLatestManualReadings(2).first().map { it.id },
        )
        assertEquals(
            listOf("m-tie-b", "m-tie-a", "m-old"),
            repository.observeLatestManualReadings(10).first().map { it.id },
        )
    }

    @Test
    fun observeHasReadingsBeforeUsesTheSourceAndExcludesHiddenRows() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "manual", utcEpochMs = 1_000).toReading())
        repository.save(TestReading(id = "cgm", utcEpochMs = 500, source = SourceId.CGM_DIRECT).toReading())
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 100, deletedAtMs = 5_000)
        insertRaw(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE, timestampUtcMs = 50)

        assertFalse(repository.observeHasReadingsBefore(SourceId.MANUAL, 1_000).first())
        assertTrue(repository.observeHasReadingsBefore(SourceId.MANUAL, 1_001).first())
        assertTrue(repository.observeHasReadingsBefore(SourceId.CGM_DIRECT, 501).first())
        assertFalse(repository.observeHasReadingsBefore(SourceId.CGM_DIRECT, 500).first())
    }

    @Test
    fun observeHasReadingsBeforeAnySourceIsStrictAndExcludesHiddenRows() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "cgm", utcEpochMs = 500, source = SourceId.CGM_DIRECT).toReading())
        repository.save(TestReading(id = "manual", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 100, deletedAtMs = 5_000)
        insertRaw(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE, timestampUtcMs = 50)

        assertFalse(repository.observeHasReadingsBefore(utcEpochMs = 500).first())
        assertTrue(repository.observeHasReadingsBefore(utcEpochMs = 501).first())
        assertTrue(repository.observeHasReadingsBefore(utcEpochMs = 1_001).first())
    }

    @Test
    fun saveRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightGlucoseRepository(database, dispatcher)
        val reading = TestReading(id = "id-1").toReading()

        repository.save(reading)
        val afterSave = dispatcher.dispatchCount
        repository.findActiveById("id-1")
        val afterFind = dispatcher.dispatchCount
        repository.update(reading.copy(value = GlucoseValue.fromMgDl(180.0)))
        val afterUpdate = dispatcher.dispatchCount
        repository.softDelete("id-1", 5_000)
        val afterSoftDelete = dispatcher.dispatchCount
        repository.restore("id-1")

        assertTrue(afterSave > 0, "save() must run on the injected I/O dispatcher")
        assertTrue(afterFind > afterSave, "findActiveById() must use it too")
        assertTrue(afterUpdate > afterFind, "update() must use it too")
        assertTrue(afterSoftDelete > afterUpdate, "softDelete() must use it too")
        assertTrue(dispatcher.dispatchCount > afterSoftDelete, "restore() must use it too")
    }

    @Test
    fun searchReadingsReturnOnlyVisibleRowsOfTheSourceWhenTheTypeMatches() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "manual", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())
        repository.save(TestReading(id = "other", utcEpochMs = 1_500, source = SourceId.CGM_DIRECT).toReading())
        insertRaw(id = "implausible", status = GlucosePlausibilityStatus.IMPLAUSIBLE, timestampUtcMs = 2_000)
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 3_000, deletedAtMs = 5_000)

        val matched = repository.observeSearchReadings(SourceId.MANUAL, searchFilter("g", true)).first()
        val missed = repository.observeSearchReadings(SourceId.MANUAL, searchFilter("x", false)).first()

        assertEquals(listOf("manual"), matched.map { it.id })
        assertTrue(missed.isEmpty())
    }

    @Test
    fun observeReadingsBetweenUsesInclusiveFromExclusiveToAndHidesSoftDeletedAndImplausible() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "before", utcEpochMs = 999).toReading())
        repository.save(TestReading(id = "from", utcEpochMs = 1_000).toReading())
        repository.save(TestReading(id = "b", utcEpochMs = 1_500).toReading())
        repository.save(TestReading(id = "a", utcEpochMs = 1_500).toReading())
        repository.save(TestReading(id = "to", utcEpochMs = 2_000).toReading())
        repository.save(
            TestReading(
                id = "implausible",
                utcEpochMs = 1_200,
                status = GlucosePlausibilityStatus.IMPLAUSIBLE,
            ).toReading(),
        )
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, timestampUtcMs = 1_300, deletedAtMs = 5_000)
        insertRaw(id = "out-of-range", status = GlucosePlausibilityStatus.OUT_OF_RANGE, timestampUtcMs = 1_400)
        insertRaw(id = "lo", status = GlucosePlausibilityStatus.LO, timestampUtcMs = 1_450)
        insertRaw(id = "hi", status = GlucosePlausibilityStatus.HI, timestampUtcMs = 1_475)

        val rows = repository.observeReadingsBetween(1_000, 2_000).first()

        assertEquals(
            listOf("from", "out-of-range", "lo", "hi", "a", "b"),
            rows.map { it.id },
        )
    }

    @Test
    fun historyRangeQueriesRunOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val repository = SqlDelightGlucoseRepository(database, dispatcher)

        repository.observeReadingsFrom(0).first()
        val afterRange = dispatcher.dispatchCount
        repository.observeManualReadingsFrom(0).first()
        val afterManualFrom = dispatcher.dispatchCount
        repository.observeReadingsBetween(0, 1).first()
        val afterBetween = dispatcher.dispatchCount
        repository.observeHasReadingsBefore(SourceId.MANUAL, 1).first()
        val afterBefore = dispatcher.dispatchCount
        repository.observeHasReadingsBefore(utcEpochMs = 1).first()
        val afterAnyBefore = dispatcher.dispatchCount
        repository.observeSearchReadings(SourceId.MANUAL, searchFilter("g", true)).first()
        val afterSearch = dispatcher.dispatchCount
        repository.observeLatestReading().first()
        val afterLatest = dispatcher.dispatchCount
        repository.observeLatestManualReadings(3).first()

        assertTrue(afterRange > 0, "observeReadingsFrom() must use the injected I/O dispatcher")
        assertTrue(afterManualFrom > afterRange, "observeManualReadingsFrom() must use it too")
        assertTrue(afterBetween > afterManualFrom, "observeReadingsBetween() must use it too")
        assertTrue(afterBefore > afterBetween, "observeHasReadingsBefore() must use it too")
        assertTrue(afterAnyBefore > afterBefore, "observeHasReadingsBefore(any source) must use it too")
        assertTrue(afterSearch > afterAnyBefore, "observeSearchReadings() must use it too")
        assertTrue(afterLatest > afterSearch, "observeLatestReading() must use it too")
        assertTrue(dispatcher.dispatchCount > afterLatest, "observeLatestManualReadings() must use it too")
    }

    @Test
    fun updateReplacesEditableFieldsByActiveIdAndKeepsProvenance() = runTest {
        val repository = repository()
        val original = TestReading(
            id = "id-1",
            status = GlucosePlausibilityStatus.OK,
            source = SourceId.XDRIP,
            externalId = "ext-1",
        ).toReading()
        repository.save(original)
        val updated = original.copy(
            value = GlucoseValue.fromMgDl(180.0),
            status = GlucosePlausibilityStatus.OUT_OF_RANGE,
            eventTime = EventTime(utcEpochMs = 1_700_000_050_000, utcOffsetSeconds = -3_600),
            updatedAtMs = 1_700_000_099_000,
        )

        repository.update(updated)

        val stored = repository.observeReadings().first().single()
        assertEquals(updated, stored)
        assertEquals(updated, repository.findActiveById("id-1"))
        assertNull(repository.findActiveById("missing"))
        assertEquals(SourceId.XDRIP, stored.source)
        assertEquals("ext-1", stored.externalId)
    }

    @Test
    fun updateIgnoresSoftDeletedRows() = runTest {
        val repository = repository()
        insertRaw(id = "deleted", status = GlucosePlausibilityStatus.OK, deletedAtMs = 5_000)
        val updated = TestReading(
            id = "deleted",
            status = GlucosePlausibilityStatus.OUT_OF_RANGE,
        ).toReading().copy(
            value = GlucoseValue.fromMgDl(180.0),
            status = GlucosePlausibilityStatus.OUT_OF_RANGE,
            updatedAtMs = 1_700_000_099_000,
        )

        repository.update(updated)

        assertNull(repository.findActiveById("deleted"))
        val audit = repository.observeAuditReadings().first().single()
        assertEquals(126.0, audit.value.mgDl)
        assertEquals(1_700_000_001_000, audit.updatedAtMs)
    }

    @Test
    fun softDeleteSetsDeletedAtFromTheArgumentAndRestoreClearsIt() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "id-1").toReading())

        assertTrue(repository.softDelete("id-1", 5_000))
        assertFalse(repository.softDelete("id-1", 6_000))
        assertFalse(repository.softDelete("missing", 6_000))
        assertNull(repository.findActiveById("id-1"))
        val deletedRow = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertEquals(5_000, deletedRow.deleted_at_ms)
        assertEquals("user", deletedRow.deleted_by)

        assertTrue(repository.restore("id-1"))
        assertFalse(repository.restore("id-1"))
        assertFalse(repository.restore("missing"))
        val restoredRow = database.glucoseReadingQueries.selectAllForAudit().executeAsList().single()
        assertNull(restoredRow.deleted_at_ms)
        assertNull(restoredRow.deleted_by)
        assertEquals("id-1", repository.findActiveById("id-1")?.id)
    }

    @Test
    fun softDeletedReadingDisappearsFromEveryReadAndRestoredReadingComesBack() = runTest {
        val repository = repository()
        repository.save(TestReading(id = "manual", utcEpochMs = 1_000, source = SourceId.MANUAL).toReading())

        suspend fun assertVisible() {
            assertEquals(listOf("manual"), repository.observeReadings().first().map { it.id })
            assertEquals(listOf("manual"), repository.observeReadingsFrom(0).first().map { it.id })
            assertTrue(repository.observeHasReadingsBefore(SourceId.MANUAL, 1_001).first())
            assertTrue(repository.observeHasReadingsBefore(utcEpochMs = 1_001).first())
            assertEquals(
                listOf("manual"),
                repository.observeSearchReadings(SourceId.MANUAL, searchFilter("g", true)).first().map { it.id },
            )
            assertEquals("manual", repository.findActiveById("manual")?.id)
            assertEquals("manual", repository.observeLatestReading().first()?.id)
            assertEquals(listOf("manual"), repository.observeLatestManualReadings(3).first().map { it.id })
        }

        suspend fun assertHidden() {
            assertTrue(repository.observeReadings().first().isEmpty())
            assertTrue(repository.observeReadingsFrom(0).first().isEmpty())
            assertFalse(repository.observeHasReadingsBefore(SourceId.MANUAL, 1_001).first())
            assertFalse(repository.observeHasReadingsBefore(utcEpochMs = 1_001).first())
            assertTrue(
                repository.observeSearchReadings(SourceId.MANUAL, searchFilter("g", true)).first().isEmpty(),
            )
            assertNull(repository.findActiveById("manual"))
            assertNull(repository.observeLatestReading().first())
            assertTrue(repository.observeLatestManualReadings(3).first().isEmpty())
        }

        assertVisible()
        assertTrue(repository.softDelete("manual", 5_000))
        assertHidden()
        assertTrue(repository.restore("manual"))
        assertVisible()
    }

    private fun searchFilter(query: String, matchGlucose: Boolean): HistorySearchFilter =
        HistorySearchFilter(
            query,
            matchGlucose,
            matchBolus = false,
            matchBasal = false,
            matchMeal = false,
            matchedSites = emptySet(),
        )

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }

    private fun TestScope.repository(): SqlDelightGlucoseRepository =
        SqlDelightGlucoseRepository(database, UnconfinedTestDispatcher(testScheduler))

    private data class TestReading(
        val id: String = "id-1",
        val status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        val utcEpochMs: Long = 1_700_000_000_000,
        val source: SourceId = SourceId.MANUAL,
        val externalId: String? = null,
    ) {
        fun toReading(): GlucoseReading = GlucoseReading(
            id = id,
            value = GlucoseValue.fromMgDl(126.0),
            status = status,
            eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 7200),
            source = source,
            externalId = externalId,
            updatedAtMs = 1_700_000_001_000,
        )
    }

    private fun insertRaw(
        id: String,
        status: GlucosePlausibilityStatus,
        deletedAtMs: Long? = null,
        source: String = "manual",
        timestampUtcMs: Long = 1_700_000_000_000,
    ) {
        database.glucoseReadingQueries.insert(
            id = id,
            timestamp_utc_ms = timestampUtcMs,
            utc_offset_sec = 7200,
            mg_dl = 126.0,
            plausibility_status = status.name,
            source = source,
            external_id = null,
            source_revision = null,
            source_channel = null,
            source_delta_mg_dl = null,
            source_trend = null,
            updated_at_ms = 1_700_000_001_000,
            deleted_at_ms = deletedAtMs,
            deleted_by = if (deletedAtMs != null) "user" else null,
        )
    }
}
