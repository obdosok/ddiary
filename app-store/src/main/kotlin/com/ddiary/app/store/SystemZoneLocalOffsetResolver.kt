package com.ddiary.app.store

import com.ddiary.common.LocalOffsetResolver
import java.time.Instant
import java.time.ZoneId

// The zone can change while the process lives, so resolve it per instant (ADR 0005).
internal class SystemZoneLocalOffsetResolver(
    private val currentZone: () -> ZoneId,
) : LocalOffsetResolver {
    override fun offsetSecondsAt(utcEpochMs: Long): Int =
        currentZone().rules.getOffset(Instant.ofEpochMilli(utcEpochMs)).totalSeconds
}
