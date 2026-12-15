package com.ddiary.app.store

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemZoneLocalOffsetResolverTest {
    @Test
    fun resolvesTheOffsetOfTheCurrentZoneInWinterAndSummer() {
        val resolver = SystemZoneLocalOffsetResolver { WARSAW }

        val winter = Instant.parse("2026-01-15T12:00:00Z").toEpochMilli()
        val summer = Instant.parse("2026-07-15T12:00:00Z").toEpochMilli()

        assertEquals(3_600, resolver.offsetSecondsAt(winter))
        assertEquals(7_200, resolver.offsetSecondsAt(summer))
    }

    private companion object {
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
    }
}
