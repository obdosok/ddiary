package com.ddiary.ui.full.home

import com.ddiary.ui.reading.LatestReadingSummary
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LevelBNotificationPartsTest {
    private val glance = LevelBGlance(
        rangeBandMgDl = 70.0 to 180.0,
        status = null,
        rangeText = "above range",
        valueColorArgb = 1,
        valueColorNightArgb = 2,
        appArrowText = "↗",
        deltaText = "+4",
        spokenSuffix = null,
    )

    private fun summary(freshness: HomeHeaderFreshness, arrow: String? = null) = LatestReadingSummary(
        valueText = "142",
        unitText = "mg/dL",
        arrowText = arrow,
        ageText = "3 min",
        freshness = freshness,
        source = HomeHeaderSource.COMPANION,
    )

    @Test
    fun freshReadingGetsTheAppArrowDeltaAndRangeText() {
        val parts = levelBNotificationParts(summary(HomeHeaderFreshness.FRESH), glance)

        assertEquals("↗ +4", parts.summary.arrowText)
        assertEquals("above range", parts.rangeText)
    }

    @Test
    fun theSourceArrowIsKeptAndTheDeltaFollowsIt() {
        val parts = levelBNotificationParts(summary(HomeHeaderFreshness.FRESH, arrow = "→"), glance)

        assertEquals("→ +4", parts.summary.arrowText)
    }

    @Test
    fun staleAndNoDataStayLevelA() {
        listOf(HomeHeaderFreshness.STALE, HomeHeaderFreshness.NO_DATA).forEach {
            val input = summary(it, arrow = null)
            val parts = levelBNotificationParts(input, glance)

            assertEquals(input, parts.summary)
            assertNull(parts.rangeText)
        }
    }

    @Test
    fun withoutLevelBStateNothingChanges() {
        val input = summary(HomeHeaderFreshness.FRESH)

        assertEquals(input, levelBNotificationParts(input, null).summary)
        assertNull(levelBNotificationParts(input, null).rangeText)
    }
}
