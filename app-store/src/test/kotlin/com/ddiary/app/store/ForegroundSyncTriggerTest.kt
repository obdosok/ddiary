package com.ddiary.app.store

import kotlin.test.Test
import kotlin.test.assertEquals

class ForegroundSyncTriggerTest {
    @Test
    fun triggersWhenTheFirstActivityStarts() {
        var triggered = 0
        val trigger = ForegroundSyncTrigger { triggered++ }

        trigger.onActivityStarted()

        assertEquals(1, triggered)
    }

    @Test
    fun doesNotTriggerAgainWhileAnotherActivityStartsInTheSameForegroundSession() {
        var triggered = 0
        val trigger = ForegroundSyncTrigger { triggered++ }

        trigger.onActivityStarted()
        trigger.onActivityStarted()
        trigger.onActivityStopped()

        assertEquals(1, triggered)
    }

    @Test
    fun triggersAgainAfterAllActivitiesStopAndOneStarts() {
        var triggered = 0
        val trigger = ForegroundSyncTrigger { triggered++ }

        trigger.onActivityStarted()
        trigger.onActivityStopped()
        trigger.onActivityStarted()

        assertEquals(2, triggered)
    }

    @Test
    fun ignoresAnUnmatchedStop() {
        var triggered = 0
        val trigger = ForegroundSyncTrigger { triggered++ }

        trigger.onActivityStopped()
        trigger.onActivityStarted()

        assertEquals(1, triggered)
    }
}
