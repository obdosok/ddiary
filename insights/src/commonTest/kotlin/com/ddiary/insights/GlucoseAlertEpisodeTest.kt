package com.ddiary.insights

import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlucoseAlertEpisodeTest {
    private val noNoData = AlertSettings(noDataMinutes = null)
    private val noRealert = AlertSettings(lowRealertMinutes = null, noDataMinutes = null)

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
    fun fiveMinuteCadenceReArmsAtFifteenMinutes() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.feed(5, 20, 100.0)

        assertFalse(h.at(15).hasClear(AlertKind.LOW))
        assertTrue(h.at(20).hasClear(AlertKind.LOW))
    }

    @Test
    fun oneMinuteCadenceReArmsAtFifteenMinutes() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.feed(1, 16, 100.0, step = 1)

        assertFalse(h.at(14).hasClear(AlertKind.LOW))
        assertTrue(h.at(16).hasClear(AlertKind.LOW))
    }

    @Test
    fun fourteenMinutesInRangeDoesNotReArm() {
        val h = AlertHarness(noRealert)
        h.add(0, 60.0)
        val postId = h.at(0).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 0)
        listOf(1, 6, 11, 15).forEach { h.add(it, 100.0) }
        assertFalse(h.at(15).hasClear(AlertKind.LOW))
        h.add(16, 60.0)

        assertTrue(h.at(16).isEmpty())
    }

    @Test
    fun inRangeReadingsWithAGapDoNotReArm() {
        val h = AlertHarness(noRealert)
        h.add(0, 60.0)
        val postId = h.at(0).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 0)
        h.add(1, 100.0)
        h.add(31, 100.0)
        assertFalse(h.at(31).hasClear(AlertKind.LOW))
        h.add(32, 60.0)

        assertTrue(h.at(32).isEmpty())
    }

    @Test
    fun newEpisodeAfterReArmPostsAgain() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        val postId = h.at(0).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 0)
        h.feed(1, 16, 100.0)
        assertTrue(h.at(16).hasClear(AlertKind.LOW))
        h.add(20, 60.0)

        assertEquals(1, h.at(20).posts(AlertKind.LOW).size)
    }

    @Test
    fun episodeThatNeverPostedEndsWithoutClear() {
        val h = AlertHarness(AlertSettings(highFirstAlertDelayMinutes = 60, noDataMinutes = null))
        h.add(0, 200.0)
        h.feed(1, 16, 100.0)

        assertTrue(h.at(16).isEmpty())
    }

    @Test
    fun endedEpisodeAndNewEpisodeInOneEvaluateClearThenPost() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.feed(5, 20, 100.0)
        h.add(25, 60.0)

        val commands = h.at(25)

        assertEquals(listOf(AlertCommand.Clear::class, AlertCommand.Post::class), commands.map { it::class })
    }

    @Test
    fun backfilledEarlierReadingKeepsTheEpisode() {
        val h = AlertHarness(noNoData)
        h.add(10, 60.0)
        val postId = h.at(10).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, postId, 10)
        h.add(5, 60.0)

        assertTrue(h.at(11).isEmpty())
    }

    @Test
    fun slidingWindowNeverClearsAnOngoingEpisode() {
        val h = AlertHarness(noNoData)
        h.feed(0, 300, 60.0)

        val commands = (0..300 step 5).flatMap { h.at(it) }

        assertFalse(commands.any { it is AlertCommand.Clear })
    }

    @Test
    fun rangeChangeThatPutsTheCurrentReadingInRangeClears() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.range = TargetRange(GlucoseValue.fromMgDl(50.0), GlucoseValue.fromMgDl(180.0))

        assertTrue(h.at(1).hasClear(AlertKind.LOW))
    }

    @Test
    fun staleReadingNeverPostsEvenOnTheFirstEvaluation() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)

        assertTrue(h.at(21).isEmpty())
    }

    @Test
    fun readingTwentyMinutesOldStillPosts() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)

        assertEquals(1, h.at(20).posts(AlertKind.LOW).size)
    }

    @Test
    fun staleReadingStopsRepeatsWithoutClearing() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)

        assertTrue((5..20 step 5).all { h.at(it).posts(AlertKind.LOW).size == 1 })
        assertTrue(h.at(25).isEmpty())
        assertTrue(h.at(60).isEmpty())
    }

    @Test
    fun acknowledgingAnEarlierEpisodesPostDoesNotStopTheNewEpisode() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        val oldPost = h.at(0).posts(AlertKind.LOW).single().postId
        h.feed(5, 20, 100.0)
        assertTrue(h.at(20).hasClear(AlertKind.LOW))
        h.add(25, 60.0)
        val newPost = h.at(25).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, oldPost, 26)

        assertTrue(newPost != oldPost)
        h.add(30, 60.0)
        assertEquals(1, h.at(30).posts(AlertKind.LOW).size)
    }

    @Test
    fun acknowledgingAnOlderPostOfTheSameEpisodeIsIgnored() {
        val h = AlertHarness(noNoData)
        h.feed(0, 15, 60.0)
        val first = h.at(0).posts(AlertKind.LOW).single().postId
        h.at(5).posts(AlertKind.LOW).single()
        h.acknowledge(AlertKind.LOW, first, 6)

        assertEquals(1, h.at(10).posts(AlertKind.LOW).size)
    }

    @Test
    fun acknowledgingTheLatestPostStopsTheRepeats() {
        val h = AlertHarness(noNoData)
        h.feed(0, 15, 60.0)
        h.at(0)
        val latest = h.at(5).posts(AlertKind.LOW).single().postId
        h.acknowledge(AlertKind.LOW, latest, 6)

        assertTrue(h.at(10).isEmpty())
    }
}
