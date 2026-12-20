package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class HealthConnectActivitySourceTest {
    private val reader = FakeHealthConnectReader().apply {
        tokens[HcRecordType.HEART_RATE] = "hr0"
        tokens[HcRecordType.STEPS] = "st0"
        tokens[HcRecordType.EXERCISE_SESSION] = "ex0"
    }
    private val now = 40 * DAY + 5 * 3_600_000L + 30_000L
    private val source = HealthConnectActivitySource(reader) { now }
    private val tracking = HealthConnectActivityCursor.Tracking("hr0", "st0", "ex0")

    private suspend fun pull(cursor: HealthConnectActivityCursor?): PullBatch<HealthConnectActivityCursor> =
        source.fetchSince(cursor).batch()

    @Test
    fun `backfill reads 30 days one UTC day per page and ends with tokens`() = runTest {
        reader.heartRate = listOf(hr("p", 0, 10 * DAY + 60_000 to 70L))
        var batch = pull(null)
        val firstDay = 10 * DAY
        assertEquals(firstDay to firstDay + DAY, reader.heartRateRanges.single())
        var pages = 1
        while (batch.hasMore) {
            batch = pull(batch.nextCursor)
            pages++
        }
        assertEquals(31, pages)
        assertEquals(tracking, batch.nextCursor)
        assertEquals(40 * DAY to ceilToMinute(now), reader.heartRateRanges.last())
        assertTrue(reader.heartRateRanges.zipWithNext().all { (a, b) -> a.second == b.first })
    }

    @Test
    fun `backfill page carries samples steps and sessions of its day only`() = runTest {
        reader.heartRate = listOf(hr("p", 3_600, 10 * DAY + 60_000 to 70L))
        reader.steps = listOf(HcStepsMinute(10 * DAY + 120_000, 3_600, 30), HcStepsMinute(11 * DAY, 0, 5))
        reader.sessions = listOf(session("s1", 10 * DAY + 1_000), session("s2", 12 * DAY))
        val events = pull(null).events
        val samples = events.only<ActivitySourceEvent.Sample>()
        assertEquals(listOf(70.0), samples.filter { it.metric == ActivityMetric.HEART_RATE }.map { it.value })
        assertEquals(listOf(30.0), samples.filter { it.metric == ActivityMetric.STEPS }.map { it.value })
        assertEquals(listOf("s1"), events.only<ActivitySourceEvent.Session>().map { it.externalId })
    }

    @Test
    fun `changes re-read the whole span of changed heart rate records`() = runTest {
        reader.changesByToken["hr0"] = HcChanges(
            "hr1",
            hasMore = false,
            upsertedSpans = listOf(
                HcSpan(T0 + 20_000, T0 + 90_000),
                HcSpan(T0 + 5 * 60_000 + 1_000, T0 + 6 * 60_000 + 1),
            ),
        )
        reader.changesByToken["st0"] = HcChanges("st1", hasMore = false)
        reader.changesByToken["ex0"] = HcChanges("ex1", hasMore = false)
        reader.heartRate = listOf(hr("p", 0, T0 + 10_000 to 80L))
        val batch = pull(tracking)
        assertEquals(T0 to T0 + 7 * 60_000, reader.heartRateRanges.single())
        assertTrue(reader.stepRanges.isEmpty())
        assertEquals(HealthConnectActivityCursor.Tracking("hr1", "st1", "ex1"), batch.nextCursor)
        assertEquals(false, batch.hasMore)
        assertEquals(1, batch.events.size)
    }

    @Test
    fun `changes re-read steps and follow hasMore`() = runTest {
        reader.changesByToken["hr0"] = HcChanges("hr1", hasMore = false)
        reader.changesByToken["st0"] =
            HcChanges("st1", hasMore = true, upsertedSpans = listOf(HcSpan(T0, T0 + 60_000)))
        reader.changesByToken["ex0"] = HcChanges("ex1", hasMore = false)
        reader.steps = listOf(HcStepsMinute(T0, 0, 12))
        val batch = pull(tracking)
        assertTrue(batch.hasMore)
        assertEquals("st1", (batch.nextCursor as HealthConnectActivityCursor.Tracking).stepsToken)
        assertEquals(12.0, batch.events.only<ActivitySourceEvent.Sample>().single().value)
        assertTrue(reader.heartRateRanges.isEmpty())
    }

    @Test
    fun `changed sessions are upserted and deleted sessions removed by id`() = runTest {
        reader.changesByToken["hr0"] = HcChanges("hr1", hasMore = false)
        reader.changesByToken["st0"] = HcChanges("st1", hasMore = false)
        reader.changesByToken["ex0"] = HcChanges(
            "ex1",
            hasMore = false,
            upsertedSessions = listOf(session("s1", T0)),
            deletedIds = listOf("gone"),
        )
        val events = pull(tracking).events
        assertEquals(listOf("s1"), events.only<ActivitySourceEvent.Session>().map { it.externalId })
        val deleted = events.only<ActivitySourceEvent.SessionDeleted>().single()
        assertEquals("gone", deleted.externalId)
        assertEquals(SourceId.HEALTH_CONNECT, deleted.source)
        assertEquals(EventTime(now, 0), deleted.eventTime)
        assertTrue(deleted.isDeleted)
    }

    @Test
    fun `expired token falls back to a fresh backfill with a new cursor`() = runTest {
        reader.changesByToken["hr0"] = HcChanges("hr0", hasMore = false, tokenExpired = true)
        reader.changesByToken["st0"] = HcChanges("st1", hasMore = false)
        reader.changesByToken["ex0"] = HcChanges("ex1", hasMore = false)
        val batch = pull(tracking)
        assertTrue(batch.hasMore)
        assertEquals(HealthConnectActivityCursor.Backfill(11 * DAY, now), batch.nextCursor)
        assertEquals(10 * DAY to 11 * DAY, reader.heartRateRanges.single())
    }

    @Test
    fun `unavailable Health Connect is a typed error`() = runTest {
        reader.accessError = HealthConnectUnavailableException()
        assertFailsWith<DomainError.Unavailable> { source.fetchSince(null) }
        assertFailsWith<DomainError.Unavailable> { source.fetchSince(tracking) }
    }

    @Test
    fun `missing permission is an unauthorized error`() = runTest {
        reader.accessError = HealthConnectPermissionException()
        assertFailsWith<DomainError.Unauthorized> { source.fetchSince(null) }
    }
}
