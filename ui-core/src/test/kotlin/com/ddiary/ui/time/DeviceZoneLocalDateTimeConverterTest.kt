package com.ddiary.ui.time

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceZoneLocalDateTimeConverterTest {
    private val warsaw: LocalDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneId.of("Europe/Warsaw"))

    @Test
    fun resolvesTheOffsetInEffectBeforeAndJustAfterAForwardDstChange() {
        val before = warsaw.toEventTime(LocalDateTime.of(2026, 3, 29, 1, 59))
        val after = warsaw.toEventTime(LocalDateTime.of(2026, 3, 29, 3, 0))

        assertEquals(3_600, before.utcOffsetSeconds)
        assertEquals(2 * 3_600, after.utcOffsetSeconds)
        assertEquals(1, before.hour)
        assertEquals(59, before.minute)
        assertEquals(3, after.hour)
        assertEquals(0, after.minute)
        assertEquals(60_000L, after.utcEpochMs - before.utcEpochMs)
    }

    @Test
    fun resolvesTheWinterAndSummerOffsetsOfTheSameZone() {
        val winter = warsaw.toEventTime(LocalDateTime.of(2026, 1, 15, 12, 0))
        val summer = warsaw.toEventTime(LocalDateTime.of(2026, 7, 15, 12, 0))

        assertEquals(3_600, winter.utcOffsetSeconds)
        assertEquals(2 * 3_600, summer.utcOffsetSeconds)
        assertEquals(12, winter.hour)
        assertEquals(12, summer.hour)
    }

    @Test
    fun usesTheSuppliedFixedZone() {
        val converter = DeviceZoneLocalDateTimeConverter(ZoneOffset.ofHours(-5))

        val eventTime = converter.toEventTime(LocalDateTime.of(2026, 12, 13, 7, 0))

        assertEquals(-5 * 3_600, eventTime.utcOffsetSeconds)
        assertEquals(7, eventTime.hour)
        assertEquals(0, eventTime.minute)
    }

    @Test
    fun shiftsALocalTimeInsideTheSpringForwardGapForward() {
        val eventTime = warsaw.toEventTime(LocalDateTime.of(2026, 3, 29, 2, 30))

        assertEquals(3, eventTime.hour)
        assertEquals(30, eventTime.minute)
        assertEquals(2 * 3_600, eventTime.utcOffsetSeconds)
    }

    @Test
    fun keepsTheEarlierOffsetForALocalTimeInTheAutumnOverlap() {
        val eventTime = warsaw.toEventTime(LocalDateTime.of(2026, 10, 25, 2, 30))

        assertEquals(2 * 3_600, eventTime.utcOffsetSeconds)
    }
}
