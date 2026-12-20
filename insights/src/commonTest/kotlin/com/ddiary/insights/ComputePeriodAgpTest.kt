package com.ddiary.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ComputePeriodAgpTest {
    private val midnight = PERIOD_NOW - 12L * 3_600_000L

    /** Local [minutes] of day [dayBack] days before the window's last midnight, under [offsetSec]. */
    private fun at(dayBack: Int, minutes: Int, mgDl: Double, offsetSec: Int = 0) =
        sample(midnight - dayBack * MS_PER_DAY + minutes * 60_000L - offsetSec * 1_000L, mgDl, offsetSec)

    @Test
    fun fiveDaysFillABinWithInterpolatedPercentiles() {
        val samples = listOf(100.0, 110.0, 120.0, 130.0, 140.0).mapIndexed { day, v -> at(day + 1, 8 * 60 + 5, v) }

        val bin = assertNotNull(metricsOf(samples).agp.bins[32])

        assertEquals(102.0, bin.outerLow, 1e-9)
        assertEquals(110.0, bin.quartileLow, 1e-9)
        assertEquals(120.0, bin.median, 1e-9)
        assertEquals(130.0, bin.quartileHigh, 1e-9)
        assertEquals(138.0, bin.outerHigh, 1e-9)
        assertEquals(1, metricsOf(samples).agp.bins.count { it != null })
    }

    @Test
    fun aBinFromFewerThanFiveDaysIsEmptyHoweverManyValuesItHas() {
        val samples = (1..4).flatMap { day ->
            (0 until 3).map { at(day, 8 * 60 + it * 5, 100.0) }
        }

        assertEquals(true, metricsOf(samples).agp.bins.all { it == null })
    }

    @Test
    fun binsFollowTheLocalTimeOfDayOfEachSamplesOwnOffset() {
        val samples = (1..3).map { at(it, 8 * 60 + 5, 100.0, offsetSec = 3_600) } +
            (4..5).map { at(it, 8 * 60 + 5, 100.0, offsetSec = 7_200) }

        val agp = metricsOf(samples).agp

        assertNotNull(agp.bins[32])
        assertEquals(1, agp.bins.count { it != null })
    }

    @Test
    fun sameUtcTimeUnderAnOffsetChangeSplitsIntoDifferentBins() {
        val utc = 8L * 3_600_000L + 5L * 60_000L
        val samples = (1..3).map { sample(midnight - it * MS_PER_DAY + utc, 100.0, offsetSec = 0) } +
            (4..5).map { sample(midnight - it * MS_PER_DAY + utc, 100.0, offsetSec = 3_600) }

        assertEquals(true, metricsOf(samples).agp.bins.all { it == null })
    }

    @Test
    fun carriedSlotsDoNotFeedTheProfile() {
        val samples = (1..4).map { at(it, 8 * 60 + 5, 100.0) } + at(5, 7 * 60 + 55, 100.0)

        val agp = metricsOf(samples).agp

        assertNull(agp.bins[32])
        assertNull(agp.bins[31])
    }

    @Test
    fun theProfileHasNinetySixBins() {
        assertEquals(96, metricsOf(listOf(slotSample(0, 100.0))).agp.bins.size)
    }
}
