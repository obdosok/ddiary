package com.ddiary.app.store

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemZoneLocalOffsetResolverTest {
    @Test
    fun resolvesTheOffsetOfTheCurrentZoneAtTheInstant() {
        var calls = 0
        val resolver = SystemZoneLocalOffsetResolver {
            if (calls++ == 0) WARSAW else MOSCOW
        }

        val winter = Instant.parse("2026-01-15T12:00:00Z").toEpochMilli()
        val summer = Instant.parse("2026-07-15T12:00:00Z").toEpochMilli()

        assertEquals(3_600, resolver.offsetSecondsAt(winter))
        assertEquals(10_800, resolver.offsetSecondsAt(summer))
    }

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
        val MOSCOW: ZoneId = ZoneId.of("Europe/Moscow")
    }
}
