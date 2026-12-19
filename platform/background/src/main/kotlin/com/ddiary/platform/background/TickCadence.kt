package com.ddiary.platform.background

/**
 * The interval policy of ADR 0009 Decision 3: the next tick comes [GRID_DELAY_MS] after the newest
 * reading; a tick that found nothing new retries every minute up to [MAX_FAST_RETRIES] times, then
 * every [IDLE_INTERVAL_MS] until data returns. It only sees a time, never a value or a source.
 */
internal object TickCadence {
    const val RETRY_INTERVAL_MS = 60_000L
    const val IDLE_INTERVAL_MS = 5 * 60_000L
    const val GRID_DELAY_MS = 5 * 60_000L + 30_000L
    const val MAX_FAST_RETRIES = 4

    /** [emptyTicks] counts consecutive ticks that found nothing newer, this one included. */
    fun nextIntervalMs(newestReadingMs: Long?, nowMs: Long, emptyTicks: Int): Long = when {
        newestReadingMs == null -> IDLE_INTERVAL_MS
        emptyTicks > MAX_FAST_RETRIES -> IDLE_INTERVAL_MS
        emptyTicks > 0 -> RETRY_INTERVAL_MS
        else -> (newestReadingMs + GRID_DELAY_MS - nowMs).coerceAtLeast(RETRY_INTERVAL_MS)
    }
}
