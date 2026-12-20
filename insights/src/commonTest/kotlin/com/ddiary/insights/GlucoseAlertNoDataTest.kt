package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlucoseAlertNoDataTest {
    private fun harness(noDataMinutes: Int?) = AlertHarness(AlertSettings(noDataMinutes = noDataMinutes)).also {
        it.add(0, 100.0)
    }

    @Test
    fun postsOnlyOnceTheGapExceedsTheDefaultTwentyMinutes() {
        val h = harness(20)

        assertTrue(h.at(20).isEmpty())
        val post = h.at(21).posts(AlertKind.NO_DATA).single()

        assertEquals("alert.no_data", post.code)
        assertEquals(AlertParams.NoData(alertMinute(0), 21), post.params)
    }

    @Test
    fun postsAtFifteenMinutes() {
        val h = harness(15)

        assertTrue(h.at(15).isEmpty())
        assertEquals(1, h.at(16).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun postsAtSixtyMinutes() {
        val h = harness(60)

        assertTrue(h.at(60).isEmpty())
        assertEquals(1, h.at(61).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun disabledNeverPosts() {
        val h = harness(null)

        assertTrue(h.at(600).isEmpty())
    }

    @Test
    fun repeatsEveryFiveMinutesUntilAcknowledged() {
        val h = harness(20)
        h.at(21)

        assertTrue(h.at(25).isEmpty())
        assertEquals(1, h.at(26).posts(AlertKind.NO_DATA).size)
        assertEquals(1, h.at(31).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun repeatsThirtyMinutesAfterAcknowledgementNotTwentyNine() {
        val h = harness(20)
        val postId = h.at(21).posts(AlertKind.NO_DATA).single().postId
        h.acknowledge(AlertKind.NO_DATA, postId, 22)

        assertTrue(h.at(26).isEmpty())
        assertTrue(h.at(51).isEmpty())
        assertEquals(1, h.at(52).posts(AlertKind.NO_DATA).size)
        assertTrue(h.at(81).isEmpty())
        assertEquals(1, h.at(82).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun acknowledgementOfAnOlderPostIsIgnored() {
        val h = harness(20)
        val first = h.at(21).posts(AlertKind.NO_DATA).single().postId
        h.at(26).posts(AlertKind.NO_DATA).single()
        h.acknowledge(AlertKind.NO_DATA, first, 27)

        assertEquals(1, h.at(31).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun clearsWhenANewReadingArrives() {
        val h = harness(20)
        h.at(21)
        h.add(30, 100.0)

        val commands = h.at(30)

        assertTrue(commands.hasClear(AlertKind.NO_DATA))
        assertTrue(commands.posts(AlertKind.NO_DATA).isEmpty())
    }

    @Test
    fun aNewGapAfterClearingPostsAgain() {
        val h = harness(20)
        h.at(21)
        h.add(30, 100.0)
        h.at(30)

        assertEquals(1, h.at(51).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun noReadingAtAllPostsNothing() {
        val h = AlertHarness()

        assertTrue(h.at(100).isEmpty())
    }
}
