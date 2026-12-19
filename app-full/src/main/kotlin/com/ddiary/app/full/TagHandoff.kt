package com.ddiary.app.full

import com.ddiary.common.Clock
import kotlinx.coroutines.CompletableDeferred

/**
 * Hands an NFC tag from the reader-mode thread to a waiting scan. A tag that arrives with no scan
 * waiting is kept for [TTL_MS], so a tap that opens the sensor screen is still read by the scan the
 * screen then starts (UI spec 0010 section 1).
 */
internal class TagHandoff<T>(private val clock: Clock) {
    private var waiter: CompletableDeferred<T>? = null
    private var stashed: Pair<T, Long>? = null

    /** True when a scan was waiting and took [tag]. */
    @Synchronized
    fun give(tag: T): Boolean {
        val current = waiter ?: return false
        waiter = null
        current.complete(tag)
        return true
    }

    @Synchronized
    fun stash(tag: T) {
        stashed = tag to clock.nowUtcEpochMs()
    }

    suspend fun await(): T {
        val deferred = claim()
        try {
            return deferred.await()
        } finally {
            release(deferred)
        }
    }

    @Synchronized
    private fun claim(): CompletableDeferred<T> {
        val fresh = stashed?.takeIf { clock.nowUtcEpochMs() - it.second in 0..TTL_MS }
        stashed = null
        return CompletableDeferred<T>().also {
            if (fresh != null) it.complete(fresh.first) else waiter = it
        }
    }

    @Synchronized
    private fun release(deferred: CompletableDeferred<T>) {
        if (waiter === deferred) waiter = null
    }

    companion object {
        const val TTL_MS = 10_000L
    }
}
