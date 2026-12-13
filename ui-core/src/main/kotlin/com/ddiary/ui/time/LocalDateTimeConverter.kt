package com.ddiary.ui.time

import com.ddiary.domain.EventTime
import java.time.LocalDateTime

/**
 * Port that converts an edited local date and time into a stored instant plus the UTC offset in
 * effect at that date and time (docs/specs/0006-ui-core.md).
 */
interface LocalDateTimeConverter {
    fun toEventTime(localDateTime: LocalDateTime): EventTime
}
