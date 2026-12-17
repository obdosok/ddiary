package com.ddiary.app.store

import com.ddiary.domain.EventTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

// The zone can change while the process lives, so resolve it per conversion (docs/specs/0006-ui-core.md).
internal class SystemZoneLocalDateTimeConverter(
    private val currentZone: () -> ZoneId,
) : LocalDateTimeConverter {
    override fun toEventTime(localDateTime: LocalDateTime): EventTime =
        DeviceZoneLocalDateTimeConverter(currentZone()).toEventTime(localDateTime)

    override fun toLocalTime(utcEpochMs: Long): LocalTime =
        DeviceZoneLocalDateTimeConverter(currentZone()).toLocalTime(utcEpochMs)
}
