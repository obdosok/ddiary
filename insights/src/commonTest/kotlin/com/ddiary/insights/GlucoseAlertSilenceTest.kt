package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GlucoseAlertSilenceTest {
    private val base = AlertSettings(highEnabled = true)

    private fun silencedUntil(minute: Int) = base.copy(silencedUntilUtcMs = alertMinute(minute))

    @Test
    fun silenceClearsShownLowOnceAndSuppressesPosts() {
        val h = AlertHarness(base.copy(noDataMinutes = null))
        h.feed(0, 5, 60.0)
        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)

        h.settings = silencedUntil(60).copy(noDataMinutes = null)
        h.add(10, 60.0)
        assertEquals(listOf<AlertCommand>(AlertCommand.Clear(AlertKind.LOW)), h.at(10))
        h.add(15, 60.0)
        assertTrue(h.at(15).isEmpty())
        h.add(25, 60.0)
        assertTrue(h.at(25).isEmpty())
    }

    @Test
    fun silenceClearsShownHighAndNoDataAndSuppressesAllThree() {
        val h = AlertHarness(base)
        h.add(0, 300.0)
        assertEquals(1, h.at(0).posts(AlertKind.HIGH).size)
        assertEquals(1, h.at(25).posts(AlertKind.NO_DATA).size)

        h.settings = silencedUntil(120)
        val commands = h.at(30)
        val expected = setOf<AlertCommand>(AlertCommand.Clear(AlertKind.HIGH), AlertCommand.Clear(AlertKind.NO_DATA))
        assertEquals(expected, commands.toSet())
        assertEquals(2, commands.size)
        assertTrue(h.at(40).isEmpty())
        h.add(45, 40.0)
        assertTrue(h.at(45).isEmpty())
    }

    @Test
    fun anEpisodeThatEndsDuringTheSilencePostsNothingAfterIt() {
        val h = AlertHarness(base.copy(noDataMinutes = null))
        h.add(0, 60.0)
        h.at(0)
        h.settings = silencedUntil(80).copy(noDataMinutes = null)
        h.at(5)
        h.feed(10, 40, 100.0)
        h.at(40)

        h.add(85, 100.0)
        assertTrue(h.at(85).isEmpty())
    }

    @Test
    fun aConditionStillPresentAfterTheSilencePostsOnceAsANewAlert() {
        val h = AlertHarness(base.copy(noDataMinutes = null))
        h.add(0, 60.0)
        val first = h.at(0).posts(AlertKind.LOW).single()
        h.acknowledge(AlertKind.LOW, first.postId, 1)
        h.settings = silencedUntil(30).copy(noDataMinutes = null)
        h.add(5, 60.0)
        h.at(5)
        h.add(25, 60.0)
        assertTrue(h.at(25).isEmpty())

        h.add(30, 60.0)
        val after = h.at(30).posts(AlertKind.LOW).single()
        assertNotEquals(first.postId, after.postId)
        h.add(31, 60.0)
        assertTrue(h.at(31).isEmpty())
    }

    @Test
    fun highFirstAlertDelayStillCountsFromTheRunStartAfterTheSilence() {
        val settings = base.copy(highFirstAlertDelayMinutes = 30, noDataMinutes = null)
        val h = AlertHarness(settings.copy(silencedUntilUtcMs = alertMinute(20)))
        h.feed(0, 15, 300.0)
        assertTrue(h.at(15).isEmpty())

        h.add(20, 300.0)
        assertTrue(h.at(20).isEmpty())
        h.add(30, 300.0)
        assertEquals(1, h.at(30).posts(AlertKind.HIGH).size)
    }

    @Test
    fun endingTheSilenceEarlyRestoresPostingAtTheNextTrigger() {
        val h = AlertHarness(silencedUntil(300).copy(noDataMinutes = null))
        h.add(0, 60.0)
        assertTrue(h.at(0).isEmpty())

        h.settings = base.copy(noDataMinutes = null)
        h.add(5, 60.0)
        assertEquals(1, h.at(5).posts(AlertKind.LOW).size)
    }

    @Test
    fun anElapsedSilenceDoesNotSuppress() {
        val h = AlertHarness(silencedUntil(0).copy(noDataMinutes = null))
        h.add(0, 60.0)

        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)
    }
}
