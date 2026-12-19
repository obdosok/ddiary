package com.ddiary.platform.background

import android.content.Context

/**
 * Partial wake lock with a timeout of at most [MAX_TIMEOUT_MS], released in every outcome. The
 * tick and a job's own bounded step (for example BLE connection setup) share these rules (ADR 0009
 * Decision 1 and 3).
 */
class BoundedWakeLock internal constructor(private val source: WakeLockSource) {
    constructor(context: Context) : this(AndroidWakeLockSource(context))

    suspend fun <T> withLock(
        tag: String,
        timeoutMs: Long = MAX_TIMEOUT_MS,
        block: suspend () -> T,
    ): T {
        require(timeoutMs in 1..MAX_TIMEOUT_MS) { "Wake lock timeout must be 1..$MAX_TIMEOUT_MS ms" }
        val handle = source.acquire(tag, timeoutMs)
        try {
            return block()
        } finally {
            handle.release()
        }
    }

    companion object {
        const val MAX_TIMEOUT_MS = 60_000L
    }
}
