package com.ddiary.domain.insulin

import com.ddiary.domain.EventTime
import kotlin.test.Test
import kotlin.test.assertEquals

class AirShotDetectionTest {
    private val baseUtcMs = 1_700_000_000_000L

    @Test
    fun flagsASingleAirShotBeforeALargerDoseWithinTheWindow() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 60, units = 6.0),
        )

        assertEquals(listOf(true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun flagsEveryReadingOfAChainLeadingToALargerDose() {
        val readings = listOf(
            reading(seconds = 0, units = 1.0),
            reading(seconds = 60, units = 2.0),
            reading(seconds = 120, units = 6.0),
        )

        assertEquals(listOf(true, true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun doesNotFlagEqualUnits() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 60, units = 2.0),
        )

        assertEquals(listOf(false, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun doesNotFlagADoseAboveTwoUnits() {
        val readings = listOf(
            reading(seconds = 0, units = 2.5),
            reading(seconds = 60, units = 6.0),
        )

        assertEquals(listOf(false, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun doesNotFlagALargerDoseOutsideTheWindow() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 121, units = 6.0),
        )

        assertEquals(listOf(false, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun flagsALargerDoseExactlyAtTheWindowBoundary() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 120, units = 6.0),
        )

        assertEquals(listOf(true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun neverFlagsTheLastReading() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 60, units = 1.5),
        )

        assertEquals(listOf(false, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun lastReadingStaysUnflaggedEvenWhenLargerThanAnEarlierSmallDose() {
        val readings = listOf(
            reading(seconds = 0, units = 1.0),
            reading(seconds = 60, units = 2.0),
        )

        assertEquals(listOf(true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun handlesUnorderedInput() {
        val readings = listOf(
            reading(seconds = 120, units = 6.0),
            reading(seconds = 0, units = 1.0),
            reading(seconds = 60, units = 2.0),
        )

        assertEquals(listOf(false, true, true), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun appliesEachAllowedWindowValue() {
        listOf(1, 2, 3, 5).forEach { minutes ->
            val inside = listOf(
                reading(seconds = 0, units = 2.0),
                reading(seconds = minutes * 60L, units = 6.0),
            )
            val outside = listOf(
                reading(seconds = 0, units = 2.0),
                reading(seconds = minutes * 60L + 1, units = 6.0),
            )

            assertEquals(listOf(true, false), detectAirShots(inside, AirShotWindow(minutes)), "window $minutes")
            assertEquals(listOf(false, false), detectAirShots(outside, AirShotWindow(minutes)), "window $minutes")
        }
    }

    @Test
    fun measuresTheWindowPerHopSoALongChainIsFlagged() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 90, units = 2.0),
            reading(seconds = 180, units = 6.0),
        )

        assertEquals(listOf(true, true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun doesNotFlagAReadingWhoseFirstHopExceedsTheWindow() {
        val readings = listOf(
            reading(seconds = 0, units = 1.0),
            reading(seconds = 150, units = 2.0),
            reading(seconds = 200, units = 6.0),
        )

        assertEquals(listOf(false, true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    @Test
    fun flagsAReadingFollowedByASmallerAirShot() {
        val readings = listOf(
            reading(seconds = 0, units = 2.0),
            reading(seconds = 60, units = 1.0),
            reading(seconds = 120, units = 6.0),
        )

        assertEquals(listOf(true, true, false), detectAirShots(readings, AirShotWindow(2)))
    }

    private fun reading(seconds: Long, units: Double) = PenDoseReading(
        relativeSeconds = seconds,
        units = InsulinUnits(units),
        eventTime = EventTime(utcEpochMs = baseUtcMs + seconds * 1_000L, utcOffsetSeconds = 0),
    )
}
