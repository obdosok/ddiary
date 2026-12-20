package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ComputePeriodMetricsSufficiencyTest {
    private fun filled(count: Int, mgDl: Double = 100.0) = (0 until count).map { slotSample(it, mgDl) }

    @Test
    fun coverageBelowSeventyPercentIsLowCoverage() {
        val result = metricsOf(filled(2822), AnalyticsPeriod.DAYS_14)

        assertEquals(Sufficiency.LOW_COVERAGE, result.sufficiency)
        assertEquals(2822.0 / 4032, result.coverage)
    }

    @Test
    fun coverageOfExactlySeventyPercentOrMoreIsEnoughForLongerPeriods() {
        assertEquals(Sufficiency.ENOUGH, metricsOf(filled(2823), AnalyticsPeriod.DAYS_14).sufficiency)
        assertEquals(Sufficiency.ENOUGH, metricsOf(filled(6048), AnalyticsPeriod.DAYS_30).sufficiency)
        assertEquals(Sufficiency.LOW_COVERAGE, metricsOf(filled(6047), AnalyticsPeriod.DAYS_30).sufficiency)
        assertEquals(Sufficiency.ENOUGH, metricsOf(filled(18144), AnalyticsPeriod.DAYS_90).sufficiency)
    }

    @Test
    fun sevenDaysWithEnoughCoverageIsShortPeriod() {
        val result = metricsOf(filled(1412), AnalyticsPeriod.DAYS_7)

        assertEquals(Sufficiency.SHORT_PERIOD, result.sufficiency)
        assertEquals(Sufficiency.LOW_COVERAGE, metricsOf(filled(1410), AnalyticsPeriod.DAYS_7).sufficiency)
    }

    @Test
    fun gmiNeedsAtLeast2880FilledSlots() {
        val short = metricsOf(filled(2879), AnalyticsPeriod.DAYS_14)

        assertNull(short.gmiPercent)
        assertNull(short.gmiMmolPerMol)
        assertNotNull(short.meanMgDl)
    }

    @Test
    fun gmiIsComputedInBothUnitsFromTheUnroundedMean() {
        val result = metricsOf(filled(2880, mgDl = 150.0), AnalyticsPeriod.DAYS_14)

        assertEquals(3.31 + 0.02392 * 150.0, assertNotNull(result.gmiPercent), 1e-9)
        assertEquals(12.71 + 4.70587 * (150.0 / 18.0182), assertNotNull(result.gmiMmolPerMol), 1e-9)
    }

    @Test
    fun aFullSevenDayWindowStaysBelowTheGmiThreshold() {
        val result = metricsOf(filled(7 * SLOT_COUNT), AnalyticsPeriod.DAYS_7)

        assertEquals(7 * SLOT_COUNT, result.filledSlots)
        assertNull(result.gmiPercent)
    }

    @Test
    fun gmiCountsCarriedSlotsAsFilled() {
        val own = (0 until 960).map { slotSample(it * 3 + 2, 100.0) }

        val result = metricsOf(own, AnalyticsPeriod.DAYS_14)

        assertEquals(2880, result.filledSlots)
        assertNotNull(result.gmiPercent)
    }
}
