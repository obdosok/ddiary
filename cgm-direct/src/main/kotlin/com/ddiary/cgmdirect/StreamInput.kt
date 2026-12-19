package com.ddiary.cgmdirect

/** What the single worker loop of a [StreamSession] consumes, so every machine call is serialised. */
internal sealed interface StreamInput {
    class Radio(val event: BleEvent) : StreamInput

    /** The result of an unlock refresh; [buffers] is null when OOP2 could not be reached. */
    class Refreshed(val baseIndex: Int, val buffers: List<ByteArray>?) : StreamInput

    /** The 1-minute tick: timers that came due while the process slept run now (ADR 0009 Decision 1). */
    data object Tick : StreamInput
}
