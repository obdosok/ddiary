package com.ddiary.platform.background

import com.ddiary.common.Clock

/**
 * A job that polls a source and follows the CGM cadence ([TickCadence]). The module knows nothing
 * about the source: the app passes what to poll, how to read the newest reading's time and what to
 * refresh after a tick.
 */
class CadencedJob(
    private val clock: Clock,
    private val poll: suspend () -> Unit,
    private val newestReadingMs: suspend () -> Long?,
    private val afterPoll: suspend () -> Unit,
) : BackgroundJob {
    private var emptyTicks = 0

    @Volatile
    override var maxTickIntervalMs: Long = TickCadence.RETRY_INTERVAL_MS
        private set

    override suspend fun onTick() {
        val before = newestReadingMs()
        // A failing poll still moves the cadence on; the failure itself is logged once by the tick runner.
        try {
            poll()
        } finally {
            advance(before)
        }
        afterPoll()
    }

    private suspend fun advance(before: Long?) {
        val after = newestReadingMs()
        val gotNewer = after != null && (before == null || after > before)
        emptyTicks = if (gotNewer) 0 else (emptyTicks + 1).coerceAtMost(MAX_COUNTED_TICKS)
        maxTickIntervalMs = TickCadence.nextIntervalMs(after, clock.nowUtcEpochMs(), emptyTicks)
    }

    private companion object {
        const val MAX_COUNTED_TICKS = 100
    }
}
