package com.ddiary.calibration

import com.ddiary.common.Clock
import kotlin.math.max
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The `sourceRevision` of every Level A write of direct CGM slots (spec 0010 item 9): the clock time, raised
 * to one above the last one when needed, so a later write always has a higher revision even inside one
 * clock millisecond. The pipeline and the coordinator share one source through [SlotCalibration].
 */
class RevisionSource(private val clock: Clock) {
    private val last = MutableStateFlow(0L)

    fun next(): Long {
        while (true) {
            val previous = last.value
            val revision = max(clock.nowUtcEpochMs(), previous + 1)
            if (last.compareAndSet(previous, revision)) return revision
        }
    }
}
