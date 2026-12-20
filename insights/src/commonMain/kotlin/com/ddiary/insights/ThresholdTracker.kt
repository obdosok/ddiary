package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

internal const val MINUTE_MS = 60_000L
internal const val UNACKNOWLEDGED_REPEAT_MS = 5L * MINUTE_MS
internal const val REARM_MS = 15L * MINUTE_MS

/** In-memory episode state of one bound; [side] is the status that counts as outside it. */
internal class ThresholdTracker(
    private val kind: AlertKind,
    private val side: RangeStatus,
    private val firstDelayMinutes: Int,
    private val realertMinutes: Int?,
) {
    private var processedUntilMs = Long.MIN_VALUE
    private var active = false
    private var outSinceMs = 0L
    private var inRangeSinceMs: Long? = null
    private var lastOut: GlucoseReading? = null
    private var posted = false
    private var acknowledged = false
    private var lastPostMs = 0L
    private var acknowledgedMs = 0L

    fun update(window: List<GlucoseReading>, range: TargetRange?, nowMs: Long): List<AlertCommand> {
        if (range == null) return endEpisode()
        val commands = mutableListOf<AlertCommand>()
        window.filter { it.eventTime.utcEpochMs > processedUntilMs }
            .sortedBy { it.eventTime.utcEpochMs }
            .forEach { reading ->
                processedUntilMs = reading.eventTime.utcEpochMs
                if (range.statusOf(reading.value, reading.status) == side) {
                    onOutside(reading)
                } else {
                    commands += onInside(reading)
                }
            }
        return commands + postIfDue(range, nowMs)
    }

    fun acknowledge(nowMs: Long) {
        if (!posted) return
        acknowledged = true
        acknowledgedMs = nowMs
    }

    private fun onOutside(reading: GlucoseReading) {
        val time = reading.eventTime.utcEpochMs
        if (!active) {
            active = true
            outSinceMs = time
        } else if (inRangeSinceMs != null) {
            outSinceMs = time
        }
        inRangeSinceMs = null
        lastOut = reading
    }

    private fun onInside(reading: GlucoseReading): List<AlertCommand> {
        if (!active) return emptyList()
        val time = reading.eventTime.utcEpochMs
        val since = inRangeSinceMs ?: time.also { inRangeSinceMs = it }
        return if (time - since >= REARM_MS) endEpisode() else emptyList()
    }

    private fun postIfDue(range: TargetRange, nowMs: Long): List<AlertCommand> {
        val reading = lastOut
        if (reading == null || !isDue(nowMs)) return emptyList()
        posted = true
        lastPostMs = nowMs
        val bound = if (side == RangeStatus.BELOW) range.low else range.high
        val params = AlertParams.Threshold(reading.value, reading.status, reading.eventTime.utcEpochMs, bound)
        return listOf(AlertCommand.Post(kind, params))
    }

    private fun isDue(nowMs: Long): Boolean = when {
        !active || inRangeSinceMs != null -> false
        !posted -> nowMs - outSinceMs >= firstDelayMinutes * MINUTE_MS
        !acknowledged -> nowMs - lastPostMs >= UNACKNOWLEDGED_REPEAT_MS
        realertMinutes != null -> nowMs - maxOf(lastPostMs, acknowledgedMs) >= realertMinutes * MINUTE_MS
        else -> false
    }

    private fun endEpisode(): List<AlertCommand> {
        val clear = if (posted) listOf(AlertCommand.Clear(kind)) else emptyList()
        active = false
        inRangeSinceMs = null
        lastOut = null
        posted = false
        acknowledged = false
        return clear
    }
}
