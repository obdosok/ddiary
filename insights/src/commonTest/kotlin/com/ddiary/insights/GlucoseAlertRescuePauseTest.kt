package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GlucoseAlertRescuePauseTest {
    private val settings = AlertSettings(noDataMinutes = 60, persistentLowMinutes = 60)

    private fun lowHarness(config: AlertSettings = settings) = AlertHarness(config).also { it.feed(0, 60, 60.0) }

    @Test
    fun carbMealDuringALowClearsItAndPausesForTheSetMinutes() {
        val h = lowHarness()
        val first = h.at(10).posts(AlertKind.LOW).single()
        val meal = listOf(alertMinute(12))

        val pauseStart = h.at(12, meal)
        assertTrue(pauseStart.hasClear(AlertKind.LOW))
        assertTrue(pauseStart.posts(AlertKind.LOW).isEmpty())
        assertTrue(h.at(20, meal).isEmpty())
        assertTrue(h.at(31, meal).isEmpty())

        val again = h.at(32, meal).posts(AlertKind.LOW).single()
        assertNotEquals(first.postId, again.postId)
    }

    @Test
    fun noLowPostsAtAllWhileTheFirstReadingIsPaused() {
        val h = lowHarness()

        assertTrue(h.at(0, listOf(alertMinute(0))).isEmpty())
        assertTrue(h.at(19, listOf(alertMinute(0))).isEmpty())
        assertEquals(1, h.at(20, listOf(alertMinute(0))).posts(AlertKind.LOW).size)
    }

    @Test
    fun mealBeforeTheEpisodeStartDoesNotPause() {
        val h = AlertHarness(settings)
        h.add(10, 100.0)
        h.feed(15, 40, 60.0)

        assertEquals(1, h.at(15, listOf(alertMinute(14))).posts(AlertKind.LOW).size)
    }

    @Test
    fun pauseOffDoesNotPause() {
        val h = lowHarness(settings.copy(rescuePauseMinutes = null))
        h.at(10)

        assertEquals(1, h.at(15, listOf(alertMinute(12))).posts(AlertKind.LOW).size)
    }

    @Test
    fun rescuePauseRangeIsFiveToFortyFive() {
        assertFailsWith<IllegalArgumentException> { AlertSettings(rescuePauseMinutes = 4) }
        assertFailsWith<IllegalArgumentException> { AlertSettings(rescuePauseMinutes = 46) }
        assertEquals(20, AlertSettings().rescuePauseMinutes)
    }

    @Test
    fun theHighAlertIsNotPaused() {
        val h = AlertHarness(AlertSettings(highEnabled = true, noDataMinutes = 60))
        h.feed(0, 30, 250.0)

        assertEquals(1, h.at(10, listOf(alertMinute(9))).posts(AlertKind.HIGH).size)
    }
}
