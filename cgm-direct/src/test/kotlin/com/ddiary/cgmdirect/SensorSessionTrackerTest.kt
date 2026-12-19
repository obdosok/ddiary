package com.ddiary.cgmdirect

import kotlin.test.Test
import kotlin.test.assertEquals

class SensorSessionTrackerTest {
    private val first = SensorSerial("0AAAAAAAAAA")
    private val second = SensorSerial("0BBBBBBBBBB")

    @Test
    fun firstScanStartsASessionWithNothingEnded() {
        assertEquals(SessionTransition.Started(first, endedSerial = null), SensorSessionTracker().onScan(first))
    }

    @Test
    fun sameSerialResumesTheSession() {
        val tracker = SensorSessionTracker()
        tracker.onScan(first)
        assertEquals(SessionTransition.Resumed(first), tracker.onScan(first))
        assertEquals(SessionTransition.Resumed(first), tracker.onScan(first))
    }

    @Test
    fun newSerialEndsThePreviousSessionAndStartsANewOne() {
        val tracker = SensorSessionTracker()
        tracker.onScan(first)
        assertEquals(SessionTransition.Started(second, endedSerial = first), tracker.onScan(second))
        assertEquals(SessionTransition.Resumed(second), tracker.onScan(second))
    }

    @Test
    fun replacingTwiceTracksTheLatestSensorAsEnded() {
        val tracker = SensorSessionTracker()
        tracker.onScan(first)
        tracker.onScan(second)
        assertEquals(SessionTransition.Started(first, endedSerial = second), tracker.onScan(first))
    }
}
