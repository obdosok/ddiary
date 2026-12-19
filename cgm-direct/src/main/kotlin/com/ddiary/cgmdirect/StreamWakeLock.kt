package com.ddiary.cgmdirect

/** The bounded wake lock the stream needs; the app adapts the platform helper to it (ADR 0009 Decision 3). */
interface StreamWakeLock {
    /** Runs [block] with a partial wake lock held for at most [timeoutMs]; released in every outcome. */
    suspend fun withLock(tag: String, timeoutMs: Long, block: suspend () -> Unit)
}
