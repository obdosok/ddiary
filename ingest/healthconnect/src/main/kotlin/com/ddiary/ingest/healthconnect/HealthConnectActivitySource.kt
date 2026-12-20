package com.ddiary.ingest.healthconnect

import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.PullBatch
import com.ddiary.domain.PullResult
import com.ddiary.domain.PullSource
import com.ddiary.domain.SourceEvent
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySourceEvent

private const val DAY_MS = 86_400_000L
private const val BACKFILL_DAYS = 30L

/**
 * Health Connect activity source (docs/specs/0005-ingestion-and-platform.md section 3): a 30-day
 * backfill one UTC day per page, then changes tokens per record type. Reads never log values.
 */
class HealthConnectActivitySource(
    private val reader: HealthConnectReader,
    private val nowMs: () -> Long = System::currentTimeMillis,
) : PullSource<HealthConnectActivityCursor> {

    override suspend fun fetchSince(cursor: HealthConnectActivityCursor?): PullResult<HealthConnectActivityCursor> =
        try {
            reader.checkAccess()
            when (cursor) {
                null -> backfillPage(startBackfill())
                is HealthConnectActivityCursor.Backfill -> backfillPage(cursor)
                is HealthConnectActivityCursor.Tracking -> trackingPage(cursor)
            }
        } catch (error: HealthConnectUnavailableException) {
            throw DomainError.Unavailable(error)
        } catch (_: HealthConnectPermissionException) {
            throw DomainError.Unauthorized()
        }

    private fun startBackfill(): HealthConnectActivityCursor.Backfill {
        val now = nowMs()
        return HealthConnectActivityCursor.Backfill(
            nextDayStartMs = (now - BACKFILL_DAYS * DAY_MS).floorDiv(DAY_MS) * DAY_MS,
            untilMs = now,
        )
    }

    private suspend fun backfillPage(
        cursor: HealthConnectActivityCursor.Backfill,
    ): PullResult<HealthConnectActivityCursor> {
        val dayStart = cursor.nextDayStartMs
        val next = dayStart + DAY_MS
        val last = next >= cursor.untilMs
        val dayEnd = if (last) ceilToMinute(maxOf(nowMs(), cursor.untilMs)) else next
        val events = readMinutes(dayStart, dayEnd, heartRate = true, steps = true) +
            reader.readSessions(dayStart, dayEnd)
                .filter { it.startMs >= dayStart && it.startMs < dayEnd }
                .map(::sessionEvent)
        val nextCursor = if (last) takeTokens() else HealthConnectActivityCursor.Backfill(next, cursor.untilMs)
        return page(events, nextCursor, hasMore = !last)
    }

    private suspend fun takeTokens() = HealthConnectActivityCursor.Tracking(
        heartRateToken = reader.changesToken(HcRecordType.HEART_RATE),
        stepsToken = reader.changesToken(HcRecordType.STEPS),
        sessionToken = reader.changesToken(HcRecordType.EXERCISE_SESSION),
    )

    private suspend fun trackingPage(
        cursor: HealthConnectActivityCursor.Tracking,
    ): PullResult<HealthConnectActivityCursor> {
        val heartRate = reader.changes(cursor.heartRateToken)
        val steps = reader.changes(cursor.stepsToken)
        val sessions = reader.changes(cursor.sessionToken)
        if (heartRate.tokenExpired || steps.tokenExpired || sessions.tokenExpired) {
            return backfillPage(startBackfill())
        }
        val events = ArrayList<SourceEvent>()
        heartRate.upsertedSpans.span()?.let { (from, to) ->
            events += readMinutes(from, to, heartRate = true, steps = false)
        }
        steps.upsertedSpans.span()?.let { (from, to) ->
            events += readMinutes(from, to, heartRate = false, steps = true)
        }
        sessions.upsertedSessions.mapTo(events, ::sessionEvent)
        sessions.deletedIds.mapTo(events) {
            ActivitySourceEvent.SessionDeleted(
                source = SourceId.HEALTH_CONNECT,
                externalId = it,
                eventTime = EventTime(nowMs(), 0),
            )
        }
        val nextCursor = HealthConnectActivityCursor.Tracking(heartRate.nextToken, steps.nextToken, sessions.nextToken)
        return page(events, nextCursor, hasMore = heartRate.hasMore || steps.hasMore || sessions.hasMore)
    }

    private fun List<HcSpan>.span(): Pair<Long, Long>? =
        if (isEmpty()) null else floorToMinute(minOf { it.startMs }) to ceilToMinute(maxOf { it.endMs })

    /** Reads whole days at a time so one aggregate call never covers a long range. */
    private suspend fun readMinutes(from: Long, to: Long, heartRate: Boolean, steps: Boolean): List<SourceEvent> {
        val events = ArrayList<SourceEvent>()
        var start = from
        while (start < to) {
            val end = minOf(start + DAY_MS, to)
            if (heartRate) events += heartRateMinutes(reader.readHeartRate(start, end), start, end)
            if (steps) events += stepMinutes(reader.readStepMinutes(start, end))
            start = end
        }
        return events
    }

    private fun page(
        events: List<SourceEvent>,
        cursor: HealthConnectActivityCursor,
        hasMore: Boolean,
    ): PullResult<HealthConnectActivityCursor> = PullResult.Page(PullBatch(events, cursor, hasMore))
}
