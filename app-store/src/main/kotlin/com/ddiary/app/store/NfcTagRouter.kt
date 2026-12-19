package com.ddiary.app.store

import com.ddiary.common.Clock

/** One NFC reader of the app: [canRead] recognises its tags by technology, [read] takes the tag over. */
internal class NfcTagReader<T>(val canRead: (T) -> Boolean, val read: (T) -> Unit)

/**
 * Routes a discovered tag to the first reader that can read it (ADR 0010 Decision 3). A tag within
 * [GUARD_MS] of the previous accepted one is ignored, so a pen resting on the phone is read once.
 */
internal class NfcTagRouter<T>(private val readers: List<NfcTagReader<T>>, private val clock: Clock) {
    private var lastAcceptedMs: Long? = null

    @Synchronized
    fun onTag(tag: T) {
        val now = clock.nowUtcEpochMs()
        val last = lastAcceptedMs
        if (last != null && now - last in 0 until GUARD_MS) return
        val reader = readers.firstOrNull { it.canRead(tag) } ?: return
        lastAcceptedMs = now
        reader.read(tag)
    }

    companion object {
        const val GUARD_MS = 4_000L
    }
}
