package com.ddiary.ui.full.home

import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange
import com.ddiary.insights.TrendArrow
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchLevelBTest {
    private val measured = TimeInRange.Measured(percent = 70, coverage = 1.0, belowShare = 0.1, aboveShare = 0.2)

    @Test
    fun aFreshReadingGetsDeltaTrendAndFlags() {
        val fields = watchFields(
            RangeStatus.ABOVE,
            GlucoseTrend(delta5MgDl = 10.0, arrow = TrendArrow.RISING_FAST),
            measured,
            DisplayUnit.MG_DL,
        )

        assertEquals("+10.0", fields.delta)
        assertEquals("SingleUp", fields.trend)
        assertEquals(true, fields.isHigh)
        assertEquals(false, fields.isLow)
    }

    @Test
    fun aBelowRangeReadingSetsOnlyIsLow() {
        val fields = watchFields(RangeStatus.BELOW, null, null, DisplayUnit.MG_DL)

        assertEquals(WatchFields(isLow = true), fields)
    }

    @Test
    fun anInRangeReadingSetsNoFlag() {
        assertEquals(WatchFields(), watchFields(RangeStatus.IN_RANGE, null, null, DisplayUnit.MG_DL))
    }

    @Test
    fun aStaleReadingKeepsOnlyTimeInRange() {
        val fields = watchFields(null, GlucoseTrend(-12.0, TrendArrow.FALLING_FAST), measured, DisplayUnit.MG_DL)

        assertEquals(WatchFields(tir = "70", tirLow = "10", tirHigh = "20"), fields)
    }

    @Test
    fun noTimeInRangeDataGivesEmptyStrings() {
        assertEquals(WatchFields(), watchFields(null, null, TimeInRange.NoData, DisplayUnit.MG_DL))
        assertEquals(WatchFields(), watchFields(null, null, null, DisplayUnit.MG_DL))
    }

    @Test
    fun aSourceTrendWinsOverTheAppTrend() {
        val trend = GlucoseTrend(10.0, TrendArrow.RISING_FAST)

        val fields = watchFields(RangeStatus.IN_RANGE, trend, null, DisplayUnit.MG_DL, sourceTrend = "Flat")

        assertEquals(WatchFields(trend = "Flat"), fields)
    }

    @Test
    fun aSourceTrendNoneOrBlankLetsTheAppTrendThrough() {
        val trend = GlucoseTrend(-3.0, TrendArrow.FLAT)

        for (source in listOf("NONE", " ", null)) {
            val fields = watchFields(RangeStatus.IN_RANGE, trend, null, DisplayUnit.MG_DL, sourceTrend = source)
            assertEquals("Flat", fields.trend)
            assertEquals("-3.0", fields.delta)
        }
    }

    @Test
    fun everyArrowHasItsXdripName() {
        val names = TrendArrow.entries.associateWith {
            watchFields(RangeStatus.IN_RANGE, GlucoseTrend(0.0, it), null, DisplayUnit.MG_DL).trend
        }

        assertEquals(
            mapOf(
                TrendArrow.FALLING_VERY_FAST to "DoubleDown",
                TrendArrow.FALLING_FAST to "SingleDown",
                TrendArrow.FALLING to "FortyFiveDown",
                TrendArrow.FLAT to "Flat",
                TrendArrow.RISING to "FortyFiveUp",
                TrendArrow.RISING_FAST to "SingleUp",
                TrendArrow.RISING_VERY_FAST to "DoubleUp",
            ),
            names,
        )
    }

    @Test
    fun deltaHasOneDecimalInBothUnitsWithADot() {
        assertEquals("+4.5", watchDelta(4.5, DisplayUnit.MG_DL))
        assertEquals("-9.0", watchDelta(-9.0, DisplayUnit.MG_DL))
        assertEquals("-0.5", watchDelta(-9.0, DisplayUnit.MMOL_L))
        assertEquals("+0.0", watchDelta(-0.01, DisplayUnit.MMOL_L))
        assertEquals("+0.0", watchDelta(0.0, DisplayUnit.MG_DL))
    }

    @Test
    fun percentsAddUpToOneHundredByLargestRemainder() {
        val thirds = TimeInRange.Measured(33, 1.0, belowShare = 0.335, aboveShare = 0.333)
        assertEquals(TirPercents(below = 34, inRange = 33, above = 33), tirPercents(thirds))

        val odd = TimeInRange.Measured(88, 1.0, belowShare = 0.055, aboveShare = 0.065)
        val result = tirPercents(odd)
        assertEquals(100, result.below + result.inRange + result.above)
        assertEquals(TirPercents(below = 6, inRange = 88, above = 6), result)
    }

    @Test
    fun percentsHandleTheEdges() {
        assertEquals(TirPercents(0, 100, 0), tirPercents(TimeInRange.Measured(100, 1.0)))
        assertEquals(TirPercents(100, 0, 0), tirPercents(TimeInRange.Measured(0, 1.0, belowShare = 1.0)))
        assertEquals(TirPercents(0, 0, 100), tirPercents(TimeInRange.Measured(0, 1.0, aboveShare = 1.0)))
    }

    private val range = TargetRange(GlucoseValue.fromMgDl(70.0), GlucoseValue.fromMgDl(180.0))

    private fun reading(time: Long, mgDl: Double, status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK) =
        WatchGraphReading(time, GlucoseValue.fromMgDl(mgDl), status)

    @Test
    fun theGraphIsSplitByTheTargetRangeWithGuides() {
        val readings = listOf(
            reading(3, 200.0),
            reading(1, 100.0),
            reading(2, 60.0),
            reading(4, 70.0),
            reading(5, 180.0),
            reading(6, 400.0, GlucosePlausibilityStatus.HI),
        )

        val lines = watchGraphLines(readings, range, DisplayUnit.MG_DL, windowStartMs = 0)

        assertEquals(
            listOf(
                WatchGraphLine("high", "0xFFFF00", listOf(3L to 200.0, 6L to 400.0)),
                WatchGraphLine("inRange", "0x00FF00", listOf(1L to 100.0, 4L to 70.0, 5L to 180.0)),
                WatchGraphLine("low", "0xFF0000", listOf(2L to 60.0)),
                WatchGraphLine("lineLow", "0x424242", listOf(0L to 70.0)),
                WatchGraphLine("lineHigh", "0x424242", listOf(0L to 180.0)),
            ),
            lines,
        )
    }

    @Test
    fun theGraphValuesFollowTheDisplayUnit() {
        val lines = watchGraphLines(listOf(reading(1, 180.0)), range, DisplayUnit.MMOL_L, windowStartMs = 7)

        assertEquals(listOf(1L to 10.0), lines.first { it.name == "inRange" }.points)
        assertEquals(listOf(7L to 3.9), lines.first { it.name == "lineLow" }.points)
        assertEquals(listOf(7L to 10.0), lines.first { it.name == "lineHigh" }.points)
    }
}
