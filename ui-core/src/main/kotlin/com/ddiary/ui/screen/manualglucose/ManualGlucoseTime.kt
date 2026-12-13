package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.Clock
import com.ddiary.domain.EventTime
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Screen-local clock and local-time converter, keeping the constructor small (docs/specs/0006-ui-core.md). */
class ManualGlucoseTime(
    private val clock: Clock,
    private val localDateTimeConverter: LocalDateTimeConverter,
) {
    fun nowUtcEpochMs(): Long = clock.nowUtcEpochMs()
    fun nowLocalDateTime(): LocalDateTime =
        Instant.ofEpochMilli(clock.nowUtcEpochMs())
            .atOffset(ZoneOffset.ofTotalSeconds(clock.currentUtcOffsetSeconds()))
            .toLocalDateTime()
    fun toEventTime(localDateTime: LocalDateTime): EventTime = localDateTimeConverter.toEventTime(localDateTime)
}
