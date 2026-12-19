package com.ddiary.cgmdirect

/** Receives the events of the stream job; called from the job's worker coroutines, never concurrently for one kind. */
fun interface DirectCgmSink {
    fun accept(event: DirectCgmEvent)
}
