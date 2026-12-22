package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSourceEvent
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val HOUR = 3_600_000L

private fun sleep(id: String, startMs: Long, hours: Long = 8, vararg stages: HcSleepStage) =
    HcSleepSession(id, startMs, 7_200, startMs + hours * HOUR, stages.toList())

class HealthConnectSleepSourceTest {
    private val reader = FakeHealthConnectReader().apply { tokens[HcRecordType.SLEEP] = "sl0" }
    private val now = 40 * DAY + 5 * HOUR + 30_000L
    private val source = HealthConnectSleepSource(reader) { now }
    private val tracking = HealthConnectSleepCursor.Tracking("sl0")

    private suspend fun pull(cursor: HealthConnectSleepCursor?): PullBatch<HealthConnectSleepCursor> =
        source.fetchSince(cursor).batch()

    private suspend fun sessionOf(session: HcSleepSession): SleepSourceEvent.Session {
        reader.sleepSessions = listOf(session)
        return pull(HealthConnectSleepCursor.Backfill(session.startMs.floorDiv(DAY) * DAY, now))
            .events.only<SleepSourceEvent.Session>().single()
    }

    @Test
    fun `backfill reads 30 days one UTC day per page and the last page takes the token`() = runTest {
        var batch = pull(null)
        assertEquals(10 * DAY to 11 * DAY, reader.sleepRanges.single())
        var pages = 1
        while (batch.hasMore) {
            batch = pull(batch.nextCursor)
            pages++
        }
        assertEquals(31, pages)
        assertEquals(tracking, batch.nextCursor)
        assertEquals(40 * DAY to ceilToMinute(now), reader.sleepRanges.last())
        assertTrue(reader.sleepRanges.zipWithNext().all { (a, b) -> a.second == b.first })
    }

    @Test
    fun `a session crossing a day boundary is read once by its start day`() = runTest {
        reader.sleepSessions = listOf(sleep("night", 10 * DAY + 22 * HOUR))
        var batch = pull(null)
        val seen = ArrayList<String>()
        while (true) {
            batch.events.only<SleepSourceEvent.Session>().mapTo(seen) { it.externalId }
            if (!batch.hasMore) break
            batch = pull(batch.nextCursor)
        }
        assertEquals(listOf("night"), seen)
    }

    @Test
    fun `session carries id offset and end`() = runTest {
        val event = sessionOf(sleep("s1", 10 * DAY + HOUR))
        assertEquals("s1", event.externalId)
        assertEquals(SourceId.HEALTH_CONNECT, event.source)
        assertEquals(EventTime(10 * DAY + HOUR, 7_200), event.start)
        assertEquals(10 * DAY + 9 * HOUR, event.endUtcMs)
        assertTrue(event.stages.isEmpty())
    }

    @Test
    fun `stage codes map and unknown or future codes become unknown`() = runTest {
        val start = 10 * DAY + HOUR
        val codes = listOf(0, 1, 2, 3, 4, 5, 6, 7, 99, -1)
        val stages = codes.mapIndexed { i, code -> HcSleepStage(start + i * 60_000, start + (i + 1) * 60_000, code) }
        val event = sessionOf(sleep("s1", start, 8, *stages.toTypedArray()))
        assertEquals(
            listOf(
                SleepStage.UNKNOWN, SleepStage.AWAKE, SleepStage.SLEEPING, SleepStage.OUT_OF_BED,
                SleepStage.LIGHT, SleepStage.DEEP, SleepStage.REM, SleepStage.AWAKE,
                SleepStage.UNKNOWN, SleepStage.UNKNOWN,
            ),
            event.stages.map { it.stage },
        )
    }

    @Test
    fun `invalid stage spans are clipped dropped and ordered`() = runTest {
        val start = 10 * DAY + HOUR
        val end = start + 8 * HOUR
        val event = sessionOf(
            sleep(
                "s1", start, 8,
                HcSleepStage(start + 4 * HOUR, start + 5 * HOUR, 5), // deep, listed before an earlier one
                HcSleepStage(start + HOUR, start + 2 * HOUR, 4),
                HcSleepStage(start + 90 * 60_000L, start + 3 * HOUR, 6), // overlaps the previous: dropped
                HcSleepStage(start + 3 * HOUR, start + 3 * HOUR, 4), // zero length
                HcSleepStage(start + 6 * HOUR, start + 5 * HOUR, 4), // negative length
                HcSleepStage(start - HOUR, start + 30 * 60_000L, 1), // starts before the session: clipped
                HcSleepStage(end - HOUR, end + HOUR, 6), // ends after the session: clipped
                HcSleepStage(end + HOUR, end + 2 * HOUR, 6), // outside: dropped
            ),
        )
        assertEquals(
            listOf(
                SleepStageSpan(SleepStage.AWAKE, start, start + 30 * 60_000L),
                SleepStageSpan(SleepStage.LIGHT, start + HOUR, start + 2 * HOUR),
                SleepStageSpan(SleepStage.DEEP, start + 4 * HOUR, start + 5 * HOUR),
                SleepStageSpan(SleepStage.REM, end - HOUR, end),
            ),
            event.stages,
        )
    }

    @Test
    fun `changes upsert sessions and follow hasMore`() = runTest {
        reader.changesByToken["sl0"] = HcChanges("sl1", hasMore = true, upsertedSleep = listOf(sleep("s1", T0)))
        val batch = pull(tracking)
        assertEquals(listOf("s1"), batch.events.only<SleepSourceEvent.Session>().map { it.externalId })
        assertEquals(HealthConnectSleepCursor.Tracking("sl1"), batch.nextCursor)
        assertTrue(batch.hasMore)
    }

    @Test
    fun `deleted sessions become deletion events`() = runTest {
        reader.changesByToken["sl0"] = HcChanges("sl1", hasMore = false, deletedIds = listOf("gone"))
        val deleted = pull(tracking).events.only<SleepSourceEvent.SessionDeleted>().single()
        assertEquals("gone", deleted.externalId)
        assertEquals(SourceId.HEALTH_CONNECT, deleted.source)
        assertEquals(EventTime(now, 0), deleted.eventTime)
        assertTrue(deleted.isDeleted)
    }

    @Test
    fun `expired token falls back to a fresh backfill`() = runTest {
        reader.changesByToken["sl0"] = HcChanges("sl0", hasMore = false, tokenExpired = true)
        val batch = pull(tracking)
        assertTrue(batch.hasMore)
        assertEquals(HealthConnectSleepCursor.Backfill(11 * DAY, now), batch.nextCursor)
        assertEquals(10 * DAY to 11 * DAY, reader.sleepRanges.single())
    }

    @Test
    fun `unavailable Health Connect is a typed error`() = runTest {
        reader.sleepAccessError = HealthConnectUnavailableException()
        assertFailsWith<DomainError.Unavailable> { source.fetchSince(null) }
        assertFailsWith<DomainError.Unavailable> { source.fetchSince(tracking) }
    }

    @Test
    fun `missing permission is an unauthorized error`() = runTest {
        reader.sleepAccessError = HealthConnectPermissionException()
        assertFailsWith<DomainError.Unauthorized> { source.fetchSince(null) }
    }

    @Test
    fun `activity access errors do not affect the sleep source`() = runTest {
        reader.accessError = HealthConnectPermissionException()
        pull(null)
    }
}
