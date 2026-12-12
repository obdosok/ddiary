package com.ddiary.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val SPRING_FORWARD_UTC_MS = 1_774_746_000_000L // 2026-03-29T01:00:00Z
private const val MARCH_29_EPOCH_DAY = 20_541L

class EventTimeTest {

    @Test
    fun followsTheRecordedOffsetAcrossADstShift() {
        val before = EventTime(utcEpochMs = SPRING_FORWARD_UTC_MS - 1_000L, utcOffsetSeconds = 3_600)
        val after = EventTime(utcEpochMs = SPRING_FORWARD_UTC_MS, utcOffsetSeconds = 7_200)

        assertLocalTime(before, MARCH_29_EPOCH_DAY, hour = 1, minute = 59, second = 59)
        assertLocalTime(after, MARCH_29_EPOCH_DAY, hour = 3, minute = 0, second = 0)
    }

    @Test
    fun derivesDifferentLocalDatesForTheSameInstantInDifferentTimezones() {
        val west = EventTime(utcEpochMs = SPRING_FORWARD_UTC_MS, utcOffsetSeconds = -25_200)
        val east = EventTime(utcEpochMs = SPRING_FORWARD_UTC_MS, utcOffsetSeconds = 19_800)

        assertLocalTime(west, MARCH_29_EPOCH_DAY - 1, hour = 18, minute = 0, second = 0)
        assertLocalTime(east, MARCH_29_EPOCH_DAY, hour = 6, minute = 30, second = 0)
        assertEquals(23_400, east.localSecondOfDay)
    }

    @Test
    fun roundsInstantsBeforeTheEpochDownToThePreviousDay() {
        val time = EventTime(utcEpochMs = -1L, utcOffsetSeconds = 0)

        assertLocalTime(time, epochDay = -1L, hour = 23, minute = 59, second = 59)
    }

    @Test
    fun acceptsOffsetsUpToEighteenHoursEitherWay() {
        assertEquals(-64_800, EventTime(utcEpochMs = 0L, utcOffsetSeconds = -64_800).utcOffsetSeconds)
        assertEquals(64_800, EventTime(utcEpochMs = 0L, utcOffsetSeconds = 64_800).utcOffsetSeconds)
    }

    @Test
    fun rejectsOffsetsBeyondEighteenHours() {
        for (offset in listOf(-64_801, 64_801, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException>("Expected rejection of offset $offset") {
                EventTime(utcEpochMs = 0L, utcOffsetSeconds = offset)
            }
        }
    }

    private fun assertLocalTime(time: EventTime, epochDay: Long, hour: Int, minute: Int, second: Int) {
        assertEquals(epochDay, time.localEpochDay)
        assertEquals(listOf(hour, minute, second), listOf(time.hour, time.minute, time.second))
    }
}
