package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ComputeTimeInRangeTest {
    private val range = TargetRange.DEFAULT
    private val now = 300_000_000L

    @Test
    fun valuesAtBothRangeEdgesCountInRange() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("low-edge", now, mgDl = 70.0),
                    reading("high-edge", now - SLOT_MS, mgDl = 180.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(100, result.percent)
        assertEquals(2.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun gapsLowerCoverageAndPercentUsesOnlyPresentSlots() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("in-range-1", now, mgDl = 120.0),
                    reading("in-range-2", now - SLOT_MS, mgDl = 150.0),
                    reading("above", now - 2 * SLOT_MS, mgDl = 200.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(67, result.percent)
        assertEquals(3.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun roundsHalfUp() {
        val readings = (0 until 8).map { slot ->
            val mgDl = if (slot == 0) 120.0 else 200.0
            reading("slot-$slot", now - slot * SLOT_MS, mgDl = mgDl)
        }

        val result = assertIs<TimeInRange.Measured>(computeTimeInRange(readings, range, now))

        assertEquals(13, result.percent)
        assertEquals(8.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun twoReadingsInOneSlotOnlyTheNewestCounts() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("older-above", now - 30_000L, mgDl = 200.0),
                    reading("newer-in-range", now, mgDl = 100.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(100, result.percent)
        assertEquals(1.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun twoChannelsInTheSameFiveMinutesCountOnceAndTiesGoToTheLargerId() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("b-channel-above", now - 1_000L, mgDl = 200.0),
                    reading("a-channel-in-range", now - 1_000L, mgDl = 100.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(0, result.percent)
        assertEquals(1.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun manualReadingsAreIgnored() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("auto-above", now - SLOT_MS, mgDl = 200.0),
                    reading("fingerstick", now, mgDl = 100.0, source = SourceId.MANUAL),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(0, result.percent)
        // the automatic reading of slot 1 is carried into slot 0, where only the ignored fingerstick sits
        assertEquals(2.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun implausibleReadingsAreIgnored() {
        assertEquals(
            TimeInRange.NoData,
            computeTimeInRange(
                readings = listOf(
                    reading("implausible", now, mgDl = 100.0, status = GlucosePlausibilityStatus.IMPLAUSIBLE),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )
    }

    @Test
    fun loCountsBelowAndHiCountsAbove() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("lo", now, mgDl = 100.0, status = GlucosePlausibilityStatus.LO),
                    reading("hi", now - SLOT_MS, mgDl = 100.0, status = GlucosePlausibilityStatus.HI),
                    reading("ok", now - 2 * SLOT_MS, mgDl = 100.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(33, result.percent)
        assertEquals(3.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun windowExcludesExactly24HoursOldAndFutureReadings() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("too-old", now - DAY_MS, mgDl = 200.0),
                    reading("at-now", now, mgDl = 100.0),
                    reading("future", now + 1, mgDl = 200.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(100, result.percent)
        assertEquals(1.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun aReadingAtTheSlotBoundaryStartsTheNextSlot() {
        val result = assertIs<TimeInRange.Measured>(
            computeTimeInRange(
                readings = listOf(
                    reading("now", now, mgDl = 100.0),
                    reading("boundary", now - SLOT_MS, mgDl = 100.0),
                ),
                range = range,
                nowUtcEpochMs = now,
            ),
        )

        assertEquals(2.0 / SLOT_COUNT, result.coverage)
    }

    @Test
    fun emptyReadingsAreNoData() {
        assertEquals(TimeInRange.NoData, computeTimeInRange(emptyList(), range, now))
    }

    @Test
    fun onlyOldReadingsAreNoData() {
        val readings = listOf(reading("exactly-24h-old", now - DAY_MS, mgDl = 100.0))

        assertEquals(TimeInRange.NoData, computeTimeInRange(readings, range, now))
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        source: SourceId = SourceId.CGM_DIRECT,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = 1_000L,
    )

    private companion object {
        const val SLOT_MS = 5L * 60L * 1_000L
        const val DAY_MS = 24L * 60L * 60L * 1_000L
        const val SLOT_COUNT = 288
    }
}
