package com.ddiary.insights

import com.ddiary.diary.GlucoseReading

internal const val NO_DATA_REPEAT_MS = 45L * MINUTE_MS

/** In-memory state of the "no glucose data" alert: never off, never paused, acknowledgements do not matter. */
internal class NoDataTracker(private val nextPostId: () -> Long) {
    private var posted = false
    private var lastPostMs = 0L
    private var gapReadingMs = 0L

    fun update(latest: GlucoseReading?, nowMs: Long, noDataMinutes: Int): List<AlertCommand> {
        val latestMs = latest?.eventTime?.utcEpochMs
        if (posted && latestMs != gapReadingMs) {
            posted = false
            return listOf(AlertCommand.Clear(AlertKind.NO_DATA)) + postIfDue(latestMs, nowMs, noDataMinutes)
        }
        return postIfDue(latestMs, nowMs, noDataMinutes)
    }

    private fun postIfDue(latestMs: Long?, nowMs: Long, noDataMinutes: Int): List<AlertCommand> {
        if (latestMs == null || !isDue(latestMs, nowMs, noDataMinutes)) return emptyList()
        posted = true
        lastPostMs = nowMs
        gapReadingMs = latestMs
        val gapMinutes = (nowMs - latestMs) / MINUTE_MS
        return listOf(AlertCommand.Post(AlertKind.NO_DATA, AlertParams.NoData(latestMs, gapMinutes), nextPostId()))
    }

    private fun isDue(latestMs: Long, nowMs: Long, noDataMinutes: Int): Boolean = when {
        nowMs - latestMs <= noDataMinutes * MINUTE_MS -> false
        !posted -> true
        else -> nowMs - lastPostMs >= NO_DATA_REPEAT_MS
    }
}
