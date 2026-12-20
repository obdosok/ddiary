package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

internal const val MINUTE_MS = 60_000L
internal const val UNACKNOWLEDGED_REPEAT_MS = 5L * MINUTE_MS
internal const val REARM_MS = 15L * MINUTE_MS
internal const val STALE_MS = 20L * MINUTE_MS

/**
 * Posting state of one bound, keyed by the start of the episode [foldEpisode] computes on every
 * trigger; [side] is the status that counts as outside the bound.
 */
internal class ThresholdTracker(
    private val kind: AlertKind,
    private val side: RangeStatus,
    private val firstDelayMinutes: Int,
    private val realertMinutes: Int?,
    private val nextPostId: () -> Long,
) {
    private var startMs: Long? = null
    private var posted = false
    private var acknowledged = false
    private var lastPostMs = 0L
    private var acknowledgedMs = 0L
    private var postId = 0L

    /** [sorted] holds the standard-visible readings ordered by event time and id. */
    fun update(sorted: List<GlucoseReading>, range: TargetRange, nowMs: Long): List<AlertCommand> {
        val episode = foldEpisode(sorted, range, side)
        val commands = mutableListOf<AlertCommand>()
        val stored = startMs
        if (stored != null && (episode == null || !continues(episode, stored, sorted.first()))) {
            commands += endStored()
        }
        if (episode == null) return commands
        startMs = episode.startMs
        if (isDue(episode, sorted.last().eventTime.utcEpochMs, nowMs)) commands += post(episode, range, nowMs)
        return commands
    }

    fun acknowledge(postId: Long, nowMs: Long) {
        if (!posted || postId != this.postId) return
        acknowledged = true
        acknowledgedMs = nowMs
    }

    // A window that slides past the episode start moves the computed start; an earlier start is a backfill.
    private fun continues(episode: ThresholdEpisode, stored: Long, first: GlucoseReading): Boolean =
        episode.startMs <= stored || episode.startMs == first.eventTime.utcEpochMs

    private fun post(episode: ThresholdEpisode, range: TargetRange, nowMs: Long): AlertCommand {
        posted = true
        lastPostMs = nowMs
        postId = nextPostId()
        val reading = episode.lastOutside
        val bound = if (side == RangeStatus.BELOW) range.low else range.high
        val params = AlertParams.Threshold(reading.value, reading.status, reading.eventTime.utcEpochMs, bound)
        return AlertCommand.Post(kind, params, postId)
    }

    private fun isDue(episode: ThresholdEpisode, newestMs: Long, nowMs: Long): Boolean = when {
        !episode.outsideNow || nowMs - newestMs > STALE_MS -> false
        !posted -> maxOf(0L, nowMs - episode.outsideRunStartMs) >= firstDelayMinutes * MINUTE_MS
        !acknowledged -> nowMs - lastPostMs >= UNACKNOWLEDGED_REPEAT_MS
        realertMinutes != null -> nowMs - maxOf(lastPostMs, acknowledgedMs) >= realertMinutes * MINUTE_MS
        else -> false
    }

    private fun endStored(): List<AlertCommand> {
        val clear = if (posted) listOf(AlertCommand.Clear(kind)) else emptyList()
        startMs = null
        posted = false
        acknowledged = false
        return clear
    }
}
