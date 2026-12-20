package com.ddiary.ingest.healthconnect

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivitySourceEvent

internal const val MINUTE_MS = 60_000L

internal fun floorToMinute(ms: Long): Long = ms.floorDiv(MINUTE_MS) * MINUTE_MS

internal fun ceilToMinute(ms: Long): Long = -((-ms).floorDiv(MINUTE_MS)) * MINUTE_MS

private class MinuteAccumulator {
    var sum = 0.0
    var count = 0
    val countByOrigin = HashMap<String, Int>()
    val firstOffsetByOrigin = HashMap<String, Int>()
}

/**
 * Averages the samples of `[startMs, endMs)` per UTC minute. The channel is the origin with the most
 * samples in that minute (ties: the smaller package name); the offset comes from that origin's record.
 */
internal fun heartRateMinutes(
    records: List<HcHeartRateRecord>,
    startMs: Long,
    endMs: Long,
): List<ActivitySourceEvent.Sample> {
    val minutes = sortedMapOf<Long, MinuteAccumulator>()
    for (record in records) {
        for (sample in record.samples) {
            if (sample.timeMs < startMs || sample.timeMs >= endMs) continue
            val acc = minutes.getOrPut(floorToMinute(sample.timeMs)) { MinuteAccumulator() }
            acc.sum += sample.beatsPerMinute
            acc.count++
            acc.countByOrigin.merge(record.origin, 1, Int::plus)
            acc.firstOffsetByOrigin.putIfAbsent(record.origin, record.offsetSeconds)
        }
    }
    return minutes.map { (minute, acc) ->
        val origin = acc.countByOrigin.entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
        ActivitySourceEvent.Sample(
            source = SourceId.HEALTH_CONNECT,
            metric = ActivityMetric.HEART_RATE,
            minuteStart = EventTime(minute, acc.firstOffsetByOrigin.getValue(origin)),
            value = acc.sum / acc.count,
            sourceChannel = origin,
        )
    }
}

internal fun stepMinutes(buckets: List<HcStepsMinute>): List<ActivitySourceEvent.Sample> =
    buckets.filter { it.count > 0 }.map {
        ActivitySourceEvent.Sample(
            source = SourceId.HEALTH_CONNECT,
            metric = ActivityMetric.STEPS,
            minuteStart = EventTime(floorToMinute(it.startMs), it.offsetSeconds),
            value = it.count.toDouble(),
        )
    }

internal fun sessionEvent(session: HcSession): ActivitySourceEvent.Session = ActivitySourceEvent.Session(
    source = SourceId.HEALTH_CONNECT,
    externalId = session.id,
    start = EventTime(session.startMs, session.startOffsetSeconds),
    endUtcMs = session.endMs,
    type = mapExerciseType(session.exerciseType),
    note = session.notes?.takeIf { it.isNotBlank() } ?: session.title?.takeIf { it.isNotBlank() },
)
