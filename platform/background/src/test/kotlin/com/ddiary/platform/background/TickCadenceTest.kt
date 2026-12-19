package com.ddiary.platform.background

import kotlin.test.Test
import kotlin.test.assertEquals

class TickCadenceTest {
    private val now = 10_000_000L

    @Test
    fun freshReadingWaitsForTheNextGridPoint() {
        assertEquals(5 * 60_000L + 30_000L - 20_000L, TickCadence.nextIntervalMs(now - 20_000L, now, 0))
    }

    @Test
    fun lateReadingRetriesInOneMinute() {
        assertEquals(60_000L, TickCadence.nextIntervalMs(now - 6 * 60_000L, now, 0))
    }

    @Test
    fun missingReadingTicksEveryFiveMinutes() {
        assertEquals(5 * 60_000L, TickCadence.nextIntervalMs(null, now, 0))
        assertEquals(5 * 60_000L, TickCadence.nextIntervalMs(null, now, 2))
    }

    @Test
    fun emptyTicksRetryEveryMinuteFourTimesThenFiveMinutes() {
        val newest = now - 7 * 60_000L
        (1..4).forEach { assertEquals(60_000L, TickCadence.nextIntervalMs(newest, now, it)) }
        assertEquals(5 * 60_000L, TickCadence.nextIntervalMs(newest, now, 5))
    }

    @Test
    fun returningDataGoesBackToTheGrid() {
        assertEquals(5 * 60_000L + 30_000L - 10_000L, TickCadence.nextIntervalMs(now - 10_000L, now, 0))
    }
}
