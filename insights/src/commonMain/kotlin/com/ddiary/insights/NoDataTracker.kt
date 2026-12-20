package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

internal const val NO_DATA_ACKNOWLEDGED_REPEAT_MS = 30L * MINUTE_MS

/** In-memory state of the "no glucose data" alert; a `null` noDataMinutes setting means off. */
internal class NoDataTracker(private val nextPostId: () -> Long) {
    private var posted = false
    private var acknowledged = false
    private var lastPostMs = 0L
    private var acknowledgedMs = 0L
    private var gapReadingMs = 0L
    private var postId = 0L

    fun update(latest: GlucoseReading?, nowMs: Long, noDataMinutes: Int?): List<AlertCommand> {
        val latestMs = latest?.eventTime?.utcEpochMs
        if (posted && (noDataMinutes == null || latestMs != gapReadingMs)) {
            return listOf(clear()) + postIfDue(latestMs, nowMs, noDataMinutes)
        }
        return postIfDue(latestMs, nowMs, noDataMinutes)
    }

    val isPosted: Boolean get() = posted

    /** Drops the posting state without a `Clear`, so a post suppressed by a silence leaves no trace. */
    fun forgetPost() {
        posted = false
        acknowledged = false
    }

    fun acknowledge(postId: Long, nowMs: Long) {
        if (!posted || postId != this.postId) return
        acknowledged = true
        acknowledgedMs = nowMs
    }

    private fun postIfDue(latestMs: Long?, nowMs: Long, noDataMinutes: Int?): List<AlertCommand> {
        if (latestMs == null || !isDue(latestMs, nowMs, noDataMinutes)) return emptyList()
        posted = true
        lastPostMs = nowMs
        gapReadingMs = latestMs
        postId = nextPostId()
        val gapMinutes = (nowMs - latestMs) / MINUTE_MS
        return listOf(AlertCommand.Post(AlertKind.NO_DATA, AlertParams.NoData(latestMs, gapMinutes), postId))
    }

    private fun isDue(latestMs: Long, nowMs: Long, noDataMinutes: Int?): Boolean = when {
        noDataMinutes == null || nowMs - latestMs <= noDataMinutes * MINUTE_MS -> false
        !posted -> true
        !acknowledged -> nowMs - lastPostMs >= UNACKNOWLEDGED_REPEAT_MS
        else -> nowMs - maxOf(lastPostMs, acknowledgedMs) >= NO_DATA_ACKNOWLEDGED_REPEAT_MS
    }

    private fun clear(): AlertCommand {
        posted = false
        acknowledged = false
        return AlertCommand.Clear(AlertKind.NO_DATA)
    }
}
