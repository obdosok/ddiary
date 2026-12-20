package com.ddiary.insights

import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ComputePeriodMetricsSlotsTest {
    @Test
    fun resultCarriesTheRangeItWasComputedAgainst() {
        val range = TargetRange(GlucoseValue.fromMgDl(80.0), GlucoseValue.fromMgDl(160.0))

        assertEquals(range, metricsOf(listOf(slotSample(0, 100.0)), range = range).targetRange)
        assertEquals(range, metricsOf(emptyList(), range = range).targetRange)
    }

    @Test
    fun noSamplesAreNoData() {
        val result = metricsOf(emptyList())

        assertEquals(Sufficiency.NO_DATA, result.sufficiency)
        assertEquals(0.0, result.coverage)
        assertEquals(0, result.filledSlots)
        assertEquals(0, result.daysWithData)
        assertEquals(0.0, result.inRange + result.below + result.above + result.veryLow + result.veryHigh)
        assertNull(result.meanMgDl)
        assertNull(result.cvPercent)
        assertNull(result.gmiPercent)
        assertNull(result.gmiMmolPerMol)
        assertEquals(96, result.agp.bins.size)
        assertEquals(true, result.agp.bins.all { it == null })
        assertEquals(PERIOD_NOW - 14 * MS_PER_DAY, result.windowStartUtcMs)
        assertEquals(PERIOD_NOW, result.windowEndUtcMs)
    }

    @Test
    fun anEmptySlotTakesTheNearerEarlierSlotAndNeverSkipsOverIt() {
        val result = metricsOf(listOf(slotSample(4, 100.0), slotSample(5, 200.0)))

        assertEquals(4, result.filledSlots)
        assertEquals(125.0, result.meanMgDl)
    }

    @Test
    fun aCarriedValueCarriesTwoSlotsAndNoFurther() {
        val result = metricsOf(listOf(slotSample(5, 100.0)))

        assertEquals(3, result.filledSlots)
    }

    @Test
    fun aGapOfThreeEmptySlotsIsNotBridged() {
        val result = metricsOf(listOf(slotSample(5, 100.0), slotSample(9, 200.0)))

        assertEquals(6, result.filledSlots)
        assertEquals(150.0, result.meanMgDl)
    }

    @Test
    fun aFifteenMinuteSourceFillsEveryInterval() {
        val samples = (0 until 20).map { slotSample(it * 3 + 2, 120.0) }

        val result = metricsOf(samples)

        assertEquals(60, result.filledSlots)
    }

    @Test
    fun nothingIsCarriedAcrossTheWindowStart() {
        val windowStart = PERIOD_NOW - 7 * MS_PER_DAY
        val before = sample(windowStart - 1, 100.0)

        assertEquals(Sufficiency.NO_DATA, metricsOf(listOf(before), AnalyticsPeriod.DAYS_7).sufficiency)

        val lastSlot = 7 * SLOT_COUNT - 1
        val inFirstSlot = metricsOf(listOf(sample(windowStart, 100.0)), AnalyticsPeriod.DAYS_7)
        assertEquals(3, inFirstSlot.filledSlots)
        assertEquals(lastSlot, ((PERIOD_NOW - 1 - windowStart) / SLOT_MS).toInt())
    }

    @Test
    fun theWindowIsHalfOpenAtNow() {
        val atNow = metricsOf(listOf(sample(PERIOD_NOW, 100.0)))
        val justBefore = metricsOf(listOf(sample(PERIOD_NOW - 1, 100.0)))

        assertEquals(0, atNow.filledSlots)
        assertEquals(1, justBefore.filledSlots)
    }

    @Test
    fun theNewestSampleOfASlotWinsAndTheLaterOneInListOrderAtATie() {
        val newestWins = metricsOf(listOf(sample(slotTime(3) - 60_000, 100.0), sample(slotTime(3), 200.0)))
        val tieLaterWins = metricsOf(listOf(sample(slotTime(3), 100.0), sample(slotTime(3), 200.0)))

        assertEquals(200.0, newestWins.meanMgDl)
        assertEquals(200.0, tieLaterWins.meanMgDl)
    }

    @Test
    fun inRangeBoundsAreInclusive() {
        val result = metricsOf(
            listOf(slotSample(0, 70.0), slotSample(1, 180.0), slotSample(2, 69.9), slotSample(3, 180.1)),
        )

        assertEquals(0.5, result.inRange)
        assertEquals(0.25, result.below)
        assertEquals(0.25, result.above)
    }

    @Test
    fun veryLowAndVeryHighUseTheFixedThresholdsAndTheLoHiFlags() {
        val result = metricsOf(
            listOf(
                slotSample(0, 53.9),
                slotSample(1, 54.0),
                slotSample(2, 250.0),
                slotSample(3, 250.1),
                slotSample(4, 65.0, GlucosePlausibilityStatus.LO),
                slotSample(5, 200.0, GlucosePlausibilityStatus.HI),
                slotSample(6, 120.0),
                slotSample(7, 120.0),
            ),
        )

        assertEquals(2.0 / 8, result.veryLow)
        assertEquals(3.0 / 8, result.below)
        assertEquals(2.0 / 8, result.veryHigh)
        assertEquals(3.0 / 8, result.above)
        assertEquals(1.0, result.below + result.inRange + result.above)
    }

    @Test
    fun loAndHiEnterTheMeanWithTheirStoredValue() {
        val result = metricsOf(
            listOf(
                slotSample(0, 40.0, GlucosePlausibilityStatus.LO),
                slotSample(1, 400.0, GlucosePlausibilityStatus.HI),
            ),
        )

        assertEquals(220.0, result.meanMgDl)
    }

    @Test
    fun meanAndCoefficientOfVariationUseThePopulationDeviation() {
        val result = metricsOf(listOf(slotSample(0, 100.0), slotSample(1, 200.0)))

        assertEquals(150.0, result.meanMgDl)
        assertEquals(50.0 / 150.0 * 100.0, assertNotNull(result.cvPercent), 1e-9)
    }

    @Test
    fun dayCountUsesEachSamplesOwnOffset() {
        val midnight = PERIOD_NOW - 12L * 3_600_000L - MS_PER_DAY
        val result = metricsOf(
            listOf(
                sample(midnight + 23 * 3_600_000L + 50 * 60_000L, 100.0, offsetSec = 0),
                sample(midnight + 23 * 3_600_000L + 55 * 60_000L, 100.0, offsetSec = 3_600),
            ),
        )

        assertEquals(2, result.daysWithData)
    }

    @Test
    fun anOffsetCanMoveASampleToTheSameLocalDay() {
        val midnight = PERIOD_NOW - 12L * 3_600_000L - MS_PER_DAY
        val result = metricsOf(
            listOf(
                sample(midnight + 23 * 3_600_000L + 50 * 60_000L, 100.0, offsetSec = -3_600),
                sample(midnight + 23 * 3_600_000L + 55 * 60_000L, 100.0, offsetSec = -3_600),
            ),
        )

        assertEquals(1, result.daysWithData)
    }

    @Test
    fun aCarriedSlotCountsTowardsCoverageButNotDaysWithData() {
        val result = metricsOf(listOf(slotSample(5, 100.0)))

        assertEquals(3.0 / (14 * SLOT_COUNT), result.coverage)
        assertEquals(1, result.daysWithData)
    }
}
