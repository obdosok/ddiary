package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class LevelBGlanceTest {
    private val formatter = GlucoseFormatter(Locale.US, UnitLabels("mg/dL", "mmol/L"))
    private val labels = LevelBGlanceLabels(
        inRange = "in range",
        belowRange = "below range",
        aboveRange = "above range",
        appComputed = "app-computed",
        trendTemplate = "%1\$s, %2\$s, %3\$s",
        deltaTemplate = "%1\$s in 5 minutes",
        plusTemplate = "plus %1\$s",
        minusTemplate = "minus %1\$s",
        trendWord = { if (it == TrendArrow.RISING) "rising" else "steady" },
    )
    private val rising = GlucoseTrend(delta5MgDl = 6.0, arrow = TrendArrow.RISING)

    private fun glance(
        status: RangeStatus?,
        trend: GlucoseTrend? = null,
        unit: DisplayUnit = DisplayUnit.MG_DL,
        range: TargetRange = TargetRange.DEFAULT,
    ) = levelBGlance(LevelBHomeState(range, status, trend, null), unit, formatter, labels)

    @Test
    fun rangeTextAndColourFollowTheSameStatus() {
        val below = glance(RangeStatus.BELOW)
        val above = glance(RangeStatus.ABOVE)

        assertEquals("below range", below.rangeText)
        assertEquals("above range", above.rangeText)
        assertNotEquals(below.valueColorArgb, above.valueColorArgb)
        assertNotEquals(below.valueColorArgb, below.valueColorNightArgb)
    }

    @Test
    fun inRangeSaysSoWithTheNeutralInk() {
        val inRange = glance(RangeStatus.IN_RANGE)

        assertEquals("in range", inRange.rangeText)
        assertNull(inRange.valueColorArgb)
        assertNull(inRange.valueColorNightArgb)
    }

    @Test
    fun noStatusMeansNoColourAndNoRangeText() {
        val stale = glance(status = null, trend = rising)

        assertNull(stale.rangeText)
        assertNull(stale.valueColorArgb)
        assertEquals("rising, plus 6 in 5 minutes, app-computed", stale.spokenSuffix)
    }

    @Test
    fun spokenSuffixNamesTheRangeAndSaysAppComputed() {
        assertEquals(
            "in range, rising, plus 6 in 5 minutes, app-computed",
            glance(RangeStatus.IN_RANGE, rising).spokenSuffix,
        )
        assertEquals("below range", glance(RangeStatus.BELOW).spokenSuffix)
        assertNull(glance(status = null).spokenSuffix)
    }

    @Test
    fun deltaIsSignedAndFollowsTheDisplayUnit() {
        assertEquals("+6", glance(null, rising).deltaText)
        assertEquals("↗", glance(null, rising).appArrowText)
        assertEquals("+0.3", glance(null, rising, DisplayUnit.MMOL_L).deltaText)
        val falling = GlucoseTrend(delta5MgDl = -6.0, arrow = TrendArrow.FALLING)
        assertEquals("minus 6", glance(null, falling).spokenSuffix?.substringAfter(", ")?.substringBefore(" in "))
    }

    @Test
    fun noTrendMeansNoArrowAndNoDelta() {
        val none = glance(RangeStatus.IN_RANGE)

        assertNull(none.appArrowText)
        assertNull(none.deltaText)
    }

    @Test
    fun bandFollowsTheUserTargetRange() {
        val range = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(140.0))

        assertEquals(80.0 to 140.0, glance(null, range = range).rangeBandMgDl)
    }
}
