package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlucoseAlertThresholdTest {
    private val noNoData = AlertSettings(noDataMinutes = null)

    @Test
    fun firstReadingBelowPostsLowWithTypedParams() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)

        val post = h.at(0).posts(AlertKind.LOW).single()

        assertEquals("alert.low", post.code)
        assertEquals(
            AlertParams.Threshold(
                GlucoseValue.fromMgDl(60.0),
                GlucosePlausibilityStatus.OK,
                alertMinute(0),
                TargetRange.DEFAULT.low,
            ),
            post.params,
        )
    }

    @Test
    fun inRangeReadingPostsNothing() {
        val h = AlertHarness(noNoData)
        h.add(0, 100.0)

        assertTrue(h.at(0).isEmpty())
    }

    @Test
    fun boundValueItselfIsInRange() {
        val h = AlertHarness(noNoData)
        h.add(0, 70.0)

        assertTrue(h.at(0).isEmpty())
    }

    @Test
    fun unacknowledgedLowRepeatsEveryFiveMinutes() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)

        assertTrue(h.at(4).isEmpty())
        assertEquals(1, h.at(5).posts(AlertKind.LOW).size)
        assertTrue(h.at(9).isEmpty())
        assertEquals(1, h.at(10).posts(AlertKind.LOW).size)
    }

    @Test
    fun acknowledgedLowStaysQuietUntilTheRealertInterval() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.acknowledge(AlertKind.LOW, 1)

        assertTrue(h.at(5).isEmpty())
        assertTrue(h.at(20).isEmpty())
        assertEquals(1, h.at(21).posts(AlertKind.LOW).size)
        assertTrue(h.at(22).isEmpty())
        assertTrue(h.at(40).isEmpty())
        assertEquals(1, h.at(41).posts(AlertKind.LOW).size)
    }

    @Test
    fun acknowledgedLowWithRealertOffNeverPostsAgain() {
        val h = AlertHarness(AlertSettings(lowRealertMinutes = null, noDataMinutes = null))
        h.add(0, 60.0)
        h.at(0)
        h.acknowledge(AlertKind.LOW, 0)

        assertTrue(h.at(120).isEmpty())
    }

    @Test
    fun loReadingCountsAsBelowEvenWithAnInRangeStoredValue() {
        val h = AlertHarness(noNoData)
        h.add(0, 100.0, GlucosePlausibilityStatus.LO)

        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)
    }

    @Test
    fun hiReadingCountsAsAbove() {
        val h = AlertHarness(noNoData)
        h.add(0, 100.0, GlucosePlausibilityStatus.HI)

        assertEquals(1, h.at(0).posts(AlertKind.HIGH).size)
    }

    @Test
    fun highPostsOnFirstReadingAboveWithDelayZero() {
        val h = AlertHarness(noNoData)
        h.add(0, 200.0)

        val post = h.at(0).posts(AlertKind.HIGH).single()

        assertEquals("alert.high", post.code)
        assertEquals(TargetRange.DEFAULT.high, (post.params as AlertParams.Threshold).bound)
    }

    @Test
    fun highWaitsForTheFirstAlertDelay() {
        val h = AlertHarness(AlertSettings(highFirstAlertDelayMinutes = 30, noDataMinutes = null))
        (0..30 step 5).forEach { h.add(it, 200.0) }

        assertTrue((0..25 step 5).all { h.at(it).isEmpty() })
        assertEquals(1, h.at(30).posts(AlertKind.HIGH).size)
    }

    @Test
    fun highDelayRestartsAfterADipBackIntoRange() {
        val h = AlertHarness(AlertSettings(highFirstAlertDelayMinutes = 30, noDataMinutes = null))
        h.add(0, 200.0)
        h.add(20, 150.0)
        h.add(25, 200.0)
        h.add(50, 200.0)

        assertTrue(h.at(50).isEmpty())
        h.add(55, 200.0)
        assertEquals(1, h.at(55).posts(AlertKind.HIGH).size)
    }

    @Test
    fun acknowledgedHighIsQuietByDefault() {
        val h = AlertHarness(noNoData)
        h.add(0, 200.0)
        h.at(0)
        h.acknowledge(AlertKind.HIGH, 0)

        assertTrue(h.at(300).isEmpty())
    }

    @Test
    fun acknowledgedHighRealertsWhenConfigured() {
        val h = AlertHarness(AlertSettings(highRealertMinutes = 60, noDataMinutes = null))
        h.add(0, 200.0)
        h.at(0)
        h.acknowledge(AlertKind.HIGH, 0)

        assertTrue(h.at(59).isEmpty())
        assertEquals(1, h.at(60).posts(AlertKind.HIGH).size)
    }

    @Test
    fun episodeEndsAfterFifteenMinutesInRangeAndClears() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.add(5, 100.0)
        h.add(10, 100.0)
        assertFalse(h.at(10).hasClear(AlertKind.LOW))
        h.add(20, 100.0)

        assertTrue(h.at(20).hasClear(AlertKind.LOW))
    }

    @Test
    fun fourteenMinutesInRangeDoesNotReArm() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.acknowledge(AlertKind.LOW, 0)
        h.add(1, 100.0)
        h.add(15, 100.0)
        h.at(15)
        h.add(16, 60.0)

        val commands = h.at(16)

        assertTrue(commands.isEmpty())
    }

    @Test
    fun newEpisodeAfterReArmPostsAgain() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.acknowledge(AlertKind.LOW, 0)
        h.add(1, 100.0)
        h.add(16, 100.0)
        h.at(16)
        h.add(20, 60.0)

        assertEquals(1, h.at(20).posts(AlertKind.LOW).size)
    }

    @Test
    fun episodeThatNeverPostedEndsWithoutClear() {
        val h = AlertHarness(AlertSettings(highFirstAlertDelayMinutes = 60, noDataMinutes = null))
        h.add(0, 200.0)
        h.add(1, 100.0)
        h.add(20, 100.0)

        assertTrue(h.at(20).isEmpty())
    }

    @Test
    fun noTargetRangeMeansNoLowOrHighAlert() {
        val h = AlertHarness(noNoData, range = null)
        h.add(0, 40.0)
        h.add(1, 300.0)

        assertTrue(h.at(1).isEmpty())
    }

    @Test
    fun removingTheRangeClearsAPostedAlert() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.range = null

        assertTrue(h.at(1).hasClear(AlertKind.LOW))
    }

    @Test
    fun implausibleReadingNeverTriggers() {
        val h = AlertHarness(noNoData)
        h.add(0, 5.0, GlucosePlausibilityStatus.IMPLAUSIBLE)
        h.add(1, 900.0, GlucosePlausibilityStatus.IMPLAUSIBLE)

        assertTrue(h.at(1).isEmpty())
    }

    @Test
    fun lowReadingThenHighReadingEndsLowAndStartsHigh() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        (5..20 step 5).forEach { h.add(it, 250.0) }

        val commands = h.at(20)

        assertTrue(commands.hasClear(AlertKind.LOW))
        assertEquals(1, commands.posts(AlertKind.HIGH).size)
    }
}
