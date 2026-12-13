package com.ddiary.app.store

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemZoneLocalDateTimeConverterTest {
    @Test
    fun resolvesTheCurrentZoneOnEveryConversion() {
        var calls = 0
        val converter = SystemZoneLocalDateTimeConverter {
            if (calls++ == 0) WARSAW else MOSCOW
        }
        val localDateTime = LocalDateTime.of(2026, 1, 15, 12, 0)

        val first = converter.toEventTime(localDateTime)
        val second = converter.toEventTime(localDateTime)

        assertEquals(3_600, first.utcOffsetSeconds)
        assertEquals(10_800, second.utcOffsetSeconds)
        assertEquals(7_200_000L, first.utcEpochMs - second.utcEpochMs)
    }

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
        val MOSCOW: ZoneId = ZoneId.of("Europe/Moscow")
    }
}
