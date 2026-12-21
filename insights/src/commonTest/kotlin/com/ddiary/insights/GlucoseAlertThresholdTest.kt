package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlucoseAlertThresholdTest {
    private val noNoData = AlertSettings(highEnabled = true, noDataMinutes = 60, persistentLowMinutes = 60)

    @Test
    fun firstReadingBelowPostsLowWithTypedParams() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)

        val post = h.at(0).posts(AlertKind.LOW).single()

        assertEquals("alert.low", post.code)
        assertEquals(1L, post.postId)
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
    fun postParamsNeverPrintHealthValues() {
        val h = AlertHarness(noNoData)
        h.add(0, 61.5)

        val text = h.at(0).posts(AlertKind.LOW).single().toString()

        assertTrue("redacted" in text)
        assertFalse("61" in text)
        assertFalse("70" in text)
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
        h.feed(0, 45, 60.0)
        val postId = h.at(0).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 1)

        assertTrue(h.at(5).isEmpty())
        assertTrue(h.at(20).isEmpty())
        assertEquals(1, h.at(21).posts(AlertKind.LOW).size)
        assertTrue(h.at(22).isEmpty())
        assertTrue(h.at(40).isEmpty())
        assertEquals(1, h.at(41).posts(AlertKind.LOW).size)
    }

    @Test
    fun acknowledgedLowWithRealertOffNeverPostsAgain() {
        val h = AlertHarness(AlertSettings(lowRealertMinutes = null, noDataMinutes = 60, persistentLowMinutes = 60))
        h.feed(0, 55, 60.0)
        val postId = h.at(0).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 0)

        assertTrue((5..55 step 5).all { h.at(it).isEmpty() })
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
        val h = AlertHarness(AlertSettings(highEnabled = true, highFirstAlertDelayMinutes = 30, noDataMinutes = 60))
        h.feed(0, 30, 200.0)

        assertTrue((0..25 step 5).all { h.at(it).isEmpty() })
        assertEquals(1, h.at(30).posts(AlertKind.HIGH).size)
    }

    @Test
    fun highDelayRestartsAfterADipBackIntoRange() {
        val h = AlertHarness(AlertSettings(highEnabled = true, highFirstAlertDelayMinutes = 30, noDataMinutes = 60))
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
        h.feed(0, 300, 200.0)
        val postId = h.at(0).posts(AlertKind.HIGH).single().postId
        h.acknowledge(AlertKind.HIGH, postId, 0)

        assertTrue((5..300 step 5).all { h.at(it).isEmpty() })
    }

    @Test
    fun acknowledgedHighRealertsWhenConfigured() {
        val h = AlertHarness(AlertSettings(highEnabled = true, highRealertMinutes = 60, noDataMinutes = 60))
        h.feed(0, 60, 200.0)
        val postId = h.at(0).posts(AlertKind.HIGH).single().postId
        h.acknowledge(AlertKind.HIGH, postId, 0)

        assertTrue((5..55 step 5).all { h.at(it).isEmpty() })
        assertEquals(1, h.at(60).posts(AlertKind.HIGH).size)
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

    @Test
    fun twoReadingsInTheSameMillisecondAreBothCounted() {
        val h = AlertHarness(noNoData)
        h.add(0, 100.0)
        h.add(0, 60.0)

        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)
    }

    @Test
    fun futureDatedReadingWithinSixtySecondsCounts() {
        val h = AlertHarness(noNoData)
        h.addAtMs(alertMinute(0) + 30_000L, 60.0)

        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)
    }
}
