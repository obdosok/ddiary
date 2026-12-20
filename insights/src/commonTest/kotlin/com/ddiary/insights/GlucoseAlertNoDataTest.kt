package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GlucoseAlertNoDataTest {
    private fun harness(noDataMinutes: Int) = AlertHarness(AlertSettings(noDataMinutes = noDataMinutes)).also {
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
    fun repeatsEveryFortyFiveMinutesWhetherAcknowledgedOrNot() {
        val h = harness(20)
        val first = h.at(21).posts(AlertKind.NO_DATA).single()

        assertTrue(h.at(25).isEmpty())
        assertTrue(h.at(65).isEmpty())
        val second = h.at(66).posts(AlertKind.NO_DATA).single()
        assertTrue(second.postId != first.postId)

        h.acknowledge(AlertKind.NO_DATA, second.postId, 70)
        assertTrue(h.at(110).isEmpty())
        assertEquals(1, h.at(111).posts(AlertKind.NO_DATA).size)
    }

    @Test
    fun hasNoOffValue() {
        assertFailsWith<IllegalArgumentException> { AlertSettings(noDataMinutes = 0) }
        assertEquals(20, AlertSettings().noDataMinutes)
    }

    @Test
    fun aMealDoesNotPauseIt() {
        val h = harness(20)

        assertEquals(1, h.at(21, listOf(alertMinute(20))).posts(AlertKind.NO_DATA).size)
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
