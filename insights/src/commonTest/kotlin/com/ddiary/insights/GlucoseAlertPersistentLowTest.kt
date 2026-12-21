package com.ddiary.insights

import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlucoseAlertPersistentLowTest {
    private val settings = AlertSettings(noDataMinutes = 60)

    private fun harness(config: AlertSettings = settings) = AlertHarness(config).also { it.feed(0, 120, 60.0) }

    private fun AlertCommand.Post.persistentMinutes(): Int? = (params as AlertParams.Threshold).persistentMinutes

    @Test
    fun startsAtTheSetMinutesAndRepeatsEveryTenMinutes() {
        val h = harness()
        h.at(0)

        assertNull(h.at(24).posts(AlertKind.LOW).firstOrNull()?.persistentMinutes())
        assertEquals(25, h.at(25).posts(AlertKind.LOW).single().persistentMinutes())
        assertTrue(h.at(34).posts(AlertKind.LOW).isEmpty())
        assertEquals(35, h.at(35).posts(AlertKind.LOW).single().persistentMinutes())
        assertEquals(45, h.at(45).posts(AlertKind.LOW).single().persistentMinutes())
    }

    @Test
    fun ignoresAcknowledgementsAndAnActivePause() {
        val h = harness()
        val meal = listOf(alertMinute(24))
        h.at(0)
        h.at(24, meal)

        val alarm = h.at(25, meal).posts(AlertKind.LOW).single()
        assertEquals(25, alarm.persistentMinutes())
        h.acknowledge(AlertKind.LOW, alarm.postId, 26)

        assertTrue(h.at(34, meal).isEmpty())
        assertEquals(35, h.at(35, meal).posts(AlertKind.LOW).single().persistentMinutes())
    }

    @Test
    fun aDipBackIntoRangeRestartsTheCount() {
        val h = AlertHarness(settings)
        h.feed(0, 20, 60.0)
        h.add(25, 100.0)
        h.feed(30, 80, 60.0)

        assertNull(h.at(40).posts(AlertKind.LOW).firstOrNull()?.persistentMinutes())
        assertEquals(25, h.at(55).posts(AlertKind.LOW).single().persistentMinutes())
    }

    @Test
    fun episodeEndClearsTheAlarm() {
        val h = harness()
        h.at(0)
        h.at(25)
        h.feed(125, 145, 100.0)

        assertTrue(h.at(145).hasClear(AlertKind.LOW))
    }

    @Test
    fun staleReadingsPostNothing() {
        val h = AlertHarness(settings)
        h.feed(0, 5, 60.0)
        h.at(0)

        assertTrue(h.at(40).posts(AlertKind.LOW).isEmpty())
    }

    @Test
    fun rangeIsTenToSixtyAndDefaultTwentyFive() {
        assertEquals(25, AlertSettings().persistentLowMinutes)
        assertFailsWith<IllegalArgumentException> { AlertSettings(persistentLowMinutes = 9) }
        assertFailsWith<IllegalArgumentException> { AlertSettings(persistentLowMinutes = 61) }
    }

    @Test
    fun paramsPrintNoValues() {
        val params = AlertParams.Threshold(
            GlucoseValue.fromMgDl(55.0),
            com.ddiary.domain.glucose.GlucosePlausibilityStatus.OK,
            0L,
            GlucoseValue.fromMgDl(70.0),
            persistentMinutes = 25,
        )

        assertEquals("Threshold(redacted)", params.toString())
    }
}
