package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ComputePeriodMetricsLargeWindowTest {
    @Test
    fun ninetyDaysOfOneMinuteSamplesCompute() {
        val samples = (0 until 90 * 24 * 60).map { minute ->
            sample(PERIOD_NOW - 1 - minute * 60_000L, 100.0 + (minute % 60))
        }.reversed()

        val result = metricsOf(samples, AnalyticsPeriod.DAYS_90)

        assertEquals(129_600, samples.size)
        assertEquals(90 * SLOT_COUNT, result.filledSlots)
        assertEquals(1.0, result.coverage)
        assertEquals(Sufficiency.ENOUGH, result.sufficiency)
        assertEquals(127.5, assertNotNull(result.meanMgDl), 1e-9)
        assertNotNull(result.gmiPercent)
        assertEquals(91, result.daysWithData)
        assertEquals(96, result.agp.bins.count { it != null })
    }
}
