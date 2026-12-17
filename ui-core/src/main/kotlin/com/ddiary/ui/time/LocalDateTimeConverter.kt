package com.ddiary.ui.time

import com.ddiary.domain.EventTime
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Port that converts between an edited local date and time and a stored instant plus the UTC offset
 * in effect at that date and time (docs/specs/0006-ui-core.md).
 */
interface LocalDateTimeConverter {
    fun toEventTime(localDateTime: LocalDateTime): EventTime

    fun toLocalTime(utcEpochMs: Long): LocalTime
}
