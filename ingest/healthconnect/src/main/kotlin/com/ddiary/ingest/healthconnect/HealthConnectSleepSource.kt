package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSourceEvent

private const val DAY_MS = 86_400_000L
private const val BACKFILL_DAYS = 30L

/**
 * Health Connect sleep source (docs/specs/0005-ingestion-and-platform.md section 3): a 30-day backfill
 * one UTC day per page by session start, then one changes token. Reads never log values.
 */
class HealthConnectSleepSource(
    private val reader: HealthConnectReader,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : PullSource<HealthConnectSleepCursor> {

    override suspend fun fetchSince(cursor: HealthConnectSleepCursor?): PullResult<HealthConnectSleepCursor> =
        try {
            reader.checkSleepAccess()
            when (cursor) {
                null -> backfillPage(startBackfill())
                is HealthConnectSleepCursor.Backfill -> backfillPage(cursor)
                is HealthConnectSleepCursor.Tracking -> trackingPage(cursor)
            }
        } catch (error: HealthConnectUnavailableException) {
            throw DomainError.Unavailable(error)
        } catch (_: HealthConnectPermissionException) {
            throw DomainError.Unauthorized()
        }

    companion object {
        /** Sync cursor and status key of this source, apart from the activity source's `health_connect` row. */
        val SYNC_KEY = SourceId("health_connect_sleep")
    }

    private fun startBackfill(): HealthConnectSleepCursor.Backfill {
        val now = nowMs()
        return HealthConnectSleepCursor.Backfill(
            nextDayStartMs = (now - BACKFILL_DAYS * DAY_MS).floorDiv(DAY_MS) * DAY_MS,
            untilMs = now,
        )
    }

    private suspend fun backfillPage(cursor: HealthConnectSleepCursor.Backfill): PullResult<HealthConnectSleepCursor> {
        val dayStart = cursor.nextDayStartMs
        val next = dayStart + DAY_MS
        val last = next >= cursor.untilMs
        val dayEnd = if (last) ceilToMinute(maxOf(nowMs(), cursor.untilMs)) else next
        // A session crossing midnight overlaps two days; only the day of its start keeps it.
        val events = reader.readSleepSessions(dayStart, dayEnd)
            .filter { it.startMs >= dayStart && it.startMs < dayEnd }
            .map(::sleepEvent)
        val nextCursor = if (last) {
            HealthConnectSleepCursor.Tracking(reader.changesToken(HcRecordType.SLEEP))
        } else {
            HealthConnectSleepCursor.Backfill(next, cursor.untilMs)
        }
        return page(events, nextCursor, hasMore = !last)
    }

    private suspend fun trackingPage(cursor: HealthConnectSleepCursor.Tracking): PullResult<HealthConnectSleepCursor> {
        val changes = reader.changes(cursor.sleepToken)
        if (changes.tokenExpired) return backfillPage(startBackfill())
        val events = ArrayList<SourceEvent>()
        changes.upsertedSleep.mapTo(events, ::sleepEvent)
        changes.deletedIds.mapTo(events) {
            SleepSourceEvent.SessionDeleted(
                source = SourceId.HEALTH_CONNECT,
                externalId = it,
                eventTime = EventTime(nowMs(), 0),
            )
        }
        return page(events, HealthConnectSleepCursor.Tracking(changes.nextToken), hasMore = changes.hasMore)
    }

    private fun page(
        events: List<SourceEvent>,
        cursor: HealthConnectSleepCursor,
        hasMore: Boolean,
    ): PullResult<HealthConnectSleepCursor> = PullResult.Page(PullBatch(events, cursor, hasMore))
}
