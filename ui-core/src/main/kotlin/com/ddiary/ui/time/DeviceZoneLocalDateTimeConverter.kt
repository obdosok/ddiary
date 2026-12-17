package com.ddiary.ui.time

import com.ddiary.domain.EventTime
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Resolves the offset in effect at the supplied local date and time in the given zone
 * (docs/specs/0006-ui-core.md); a DST gap or overlap is decided by the zone rules, and the
 * composition root supplies the device zone so this class never reads it.
 */
class DeviceZoneLocalDateTimeConverter(private val zoneId: ZoneId) : LocalDateTimeConverter {
    override fun toEventTime(localDateTime: LocalDateTime): EventTime {
        val zoned = ZonedDateTime.of(localDateTime, zoneId)
        return EventTime(zoned.toInstant().toEpochMilli(), zoned.offset.totalSeconds)
    }

    override fun toLocalTime(utcEpochMs: Long): LocalTime =
        Instant.ofEpochMilli(utcEpochMs).atZone(zoneId).toLocalTime()
}
