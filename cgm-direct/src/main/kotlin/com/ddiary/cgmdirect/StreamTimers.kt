package com.ddiary.cgmdirect

import com.ddiary.common.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The machine's timers as coroutines that post [BleEvent.TimerFired], with their wall-clock due times. */
internal class StreamTimers(
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val inbox: Channel<StreamInput>,
) {
    private class Due(val job: Job, val dueAtMs: Long)

    private val timers = mutableMapOf<BleTimer, Due>()

    fun schedule(timer: BleTimer, delayMs: Long) {
        cancel(timer)
        val job = scope.launch {
            delay(delayMs)
            inbox.send(StreamInput.Radio(BleEvent.TimerFired(timer)))
        }
        timers[timer] = Due(job, clock.nowUtcEpochMs() + delayMs)
    }

    fun cancel(timer: BleTimer) {
        timers.remove(timer)?.job?.cancel()
    }

    /** Removes and returns the timers whose wall-clock time has passed (coroutine delays stop in Doze). */
    fun takeOverdue(): List<BleTimer> {
        val now = clock.nowUtcEpochMs()
        val overdue = timers.filterValues { it.dueAtMs <= now }.keys.toList()
        overdue.forEach(::cancel)
        return overdue
    }
}
