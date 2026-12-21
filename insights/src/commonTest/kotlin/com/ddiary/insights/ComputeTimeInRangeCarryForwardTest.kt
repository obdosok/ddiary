package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ComputeTimeInRangeCarryForwardTest {
    private val now = 300_000_000L

    private fun measured(vararg slotsAndValues: Pair<Int, Double>): TimeInRange.Measured {
        val readings = slotsAndValues.map { (slot, mgDl) ->
            GlucoseReading(
                id = "r$slot",
                value = GlucoseValue.fromMgDl(mgDl),
                status = GlucosePlausibilityStatus.OK,
                eventTime = EventTime(utcEpochMs = now - slot * SLOT_MS - 1, utcOffsetSeconds = 0),
                source = SourceId.CGM_DIRECT,
                externalId = null,
                updatedAtMs = 1_000L,
            )
        }
        return assertIs<TimeInRange.Measured>(computeTimeInRange(readings, TargetRange.DEFAULT, now))
    }

    @Test
    fun aFifteenMinuteSourceFillsAllThreeSlotsOfEachInterval() {
        val result = measured(*(0 until 10).map { (it * 3 + 2) to 120.0 }.toTypedArray())

        assertEquals(30.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun jitterOfSixToSevenMinutesLeavesNoEmptySlot() {
        val result = measured(2 to 120.0, 3 to 120.0, 5 to 120.0, 7 to 120.0, 8 to 120.0)

        assertEquals(9.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun aTwentyMinuteGapStaysEmptyAfterTwoSlots() {
        val result = measured(4 to 100.0, 8 to 200.0)

        assertEquals(6.0 / SLOT_COUNT, result.coverage)
        assertEquals(50, result.percent)
    }

    @Test
    fun aCarriedValueNeverCarriesOn() {
        val result = measured(5 to 100.0)

        assertEquals(3.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun carriedSlotsCountInPercentAndBelowAndAboveShares() {
        val result = measured(5 to 50.0, 9 to 250.0)

        assertEquals(0, result.percent)
        assertEquals(0.5, result.belowShare)
        assertEquals(0.5, result.aboveShare)
    }
}
