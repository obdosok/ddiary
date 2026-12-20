package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GlucoseAlertEnableTest {
    private val noNoData = AlertSettings(noDataMinutes = null)

    @Test
    fun highIsOffAndLowIsOnByDefault() {
        val defaults = AlertSettings()

        assertTrue(defaults.lowEnabled)
        assertFalse(defaults.highEnabled)
    }

    @Test
    fun highReadingPostsNothingWhileHighIsOff() {
        val h = AlertHarness(noNoData)
        h.add(0, 300.0)

        assertTrue(h.at(0).isEmpty())
    }

    @Test
    fun disablingLowMidEpisodeClearsOnceAndStopsPosting() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        assertEquals(1, h.at(0).posts(AlertKind.LOW).size)

        h.settings = noNoData.copy(lowEnabled = false)
        h.add(5, 60.0)
        assertEquals(listOf<AlertCommand>(AlertCommand.Clear(AlertKind.LOW)), h.at(5))
        h.add(10, 60.0)
        assertTrue(h.at(10).isEmpty())
    }

    @Test
    fun disablingHighMidEpisodeClearsOnceAndStopsPosting() {
        val h = AlertHarness(noNoData.copy(highEnabled = true))
        h.add(0, 300.0)
        assertEquals(1, h.at(0).posts(AlertKind.HIGH).size)

        h.settings = noNoData
        h.add(5, 300.0)
        assertEquals(listOf<AlertCommand>(AlertCommand.Clear(AlertKind.HIGH)), h.at(5))
        h.add(10, 300.0)
        assertTrue(h.at(10).isEmpty())
    }

    @Test
    fun reEnablingPostsAgainOnlyWhileTheConditionHolds() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        h.at(0)
        h.settings = noNoData.copy(lowEnabled = false)
        h.add(5, 60.0)
        h.at(5)

        h.settings = noNoData
        h.add(10, 60.0)
        assertEquals(1, h.at(10).posts(AlertKind.LOW).size)

        h.settings = noNoData.copy(lowEnabled = false)
        h.add(15, 60.0)
        h.at(15)
        h.settings = noNoData
        h.add(20, 100.0)
        assertTrue(h.at(20).isEmpty())
    }

    @Test
    fun aSettingsChangeKeepsTheEpisodeOfAnotherKind() {
        val h = AlertHarness(noNoData)
        h.add(0, 60.0)
        val first = h.at(0).posts(AlertKind.LOW).single()
        h.acknowledge(AlertKind.LOW, first.postId, 0)

        h.settings = noNoData.copy(highEnabled = true, highRealertMinutes = 60)
        h.add(5, 60.0)

        assertTrue(h.at(5).isEmpty())
    }
}
