package com.ddiary.ui.full.analytics

import com.ddiary.ui.full.R
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnalyticsFormatTest {
    @Test
    fun bandSharesSplitAboveAndBelowIntoHighAndVeryHigh() {
        val shares = metrics().copy(veryLow = 0.01).bandShares()
        assertEquals(0.06, shares.getValue(Band.VERY_HIGH), 1e-9)
        assertEquals(0.20, shares.getValue(Band.HIGH), 1e-9)
        assertEquals(0.69, shares.getValue(Band.IN_RANGE), 1e-9)
        assertEquals(0.04, shares.getValue(Band.LOW), 1e-9)
        assertEquals(0.01, shares.getValue(Band.VERY_LOW), 1e-9)
    }

    @Test
    fun aShareAboveZeroThatRoundsToZeroIsUnderOnePercent() {
        assertTrue(isUnderOnePercent(0.004))
        assertFalse(isUnderOnePercent(0.0))
        assertFalse(isUnderOnePercent(0.005))
        assertEquals(0, roundedPercent(0.004))
        assertEquals(69, roundedPercent(0.69))
    }

    @Test
    fun floatingNoiseAfterSubtractionIsNotUnderOnePercent() {
        val shares = metrics().copy(below = 0.05, veryLow = 0.05).bandShares()
        assertFalse(isUnderOnePercent(shares.getValue(Band.LOW)))
    }

    @Test
    fun theTiedGoalsShowOnlyForSeventyToOneEighty() {
        assertTrue(range(70.0, 180.0).isConsensusRange())
        assertFalse(range(80.0, 160.0).isConsensusRange())
        assertTrue(range(70.27, 180.18).isConsensusRange())
        assertEquals(R.string.analytics_goal_in_range, goalRes(Band.IN_RANGE, true))
        assertEquals(R.string.analytics_goal_low_together, goalRes(Band.LOW, true))
        assertEquals(R.string.analytics_goal_high_together, goalRes(Band.HIGH, true))
        assertNull(goalRes(Band.IN_RANGE, false))
        assertNull(goalRes(Band.LOW, false))
        assertNull(goalRes(Band.HIGH, false))
        assertEquals(R.string.analytics_goal_very_low, goalRes(Band.VERY_LOW, false))
        assertEquals(R.string.analytics_goal_very_high, goalRes(Band.VERY_HIGH, false))
    }

    @Test
    fun barSegmentsDropZeroKeepSmallOnesAtTheMinimumAndFillTheTotal() {
        val heights = barSegmentHeights(listOf(0.06, 0.20, 0.69, 0.04, 0.0), total = 200f, minHeight = 2f)
        assertEquals(0f, heights[4])
        assertEquals(200f, heights.sum(), 0.01f)
        val tiny = barSegmentHeights(listOf(0.001, 0.999), total = 200f, minHeight = 2f)
        assertEquals(2f, tiny[0])
        assertEquals(198f, tiny[1], 0.01f)
    }

    @Test
    fun gmiTextUsesOneDecimalAndTheLocaleSeparator() {
        assertEquals("7.1", gmiPercentText(7.14, Locale.US))
        assertEquals("7,1", gmiPercentText(7.14, Locale.forLanguageTag("ru")))
    }

    @Test
    fun periodLineDatesUseTheLocalDates() {
        val start = 1_798_761_600_000L // 2027-01-01T00:00Z
        val (from, to) = periodLineDates(start, start + 13 * DAY_MS, Locale.US, ZoneId.of("UTC"))
        assertEquals("1 Jan", from)
        assertEquals("14 Jan", to)
    }

    @Test
    fun agpTopIsTwoFiftyOrTheHighestOuterValue() {
        assertEquals(250.0, agpTopMgDl(profile(null).bins), 0.0)
        assertEquals(250.0, agpTopMgDl(listOf(bin(100.0))), 0.0)
        assertEquals(330.0, agpTopMgDl(listOf(bin(260.0))), 0.0)
    }

    @Test
    fun emptyBinsBreakTheRuns() {
        val bins = List(96) { if (it in listOf(3, 4, 5, 9, 95)) bin(120.0) else null }
        assertEquals(listOf(3..5, 9..9, 95..95), agpRuns(bins))
        assertTrue(agpRuns(profile(null).bins).isEmpty())
    }

    @Test
    fun binTimeAndMedianExtremes() {
        assertEquals("00:00", agpBinTime(0))
        assertEquals("06:30", agpBinTime(26))
        assertEquals("23:45", agpBinTime(95))
        assertEquals(0 to 95, agpMedianExtremes(profile().bins))
        assertNull(agpMedianExtremes(profile(null).bins))
    }
}
