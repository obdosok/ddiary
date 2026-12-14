package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Time chip state of a new record: "Now" until changed, offsets add up, a picked future instant is
 * clamped to now (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
data class TimeChipState(
    val anchor: EventTime,
    val selected: EventTime,
    val changed: Boolean,
    val futureClamped: Boolean,
    val pendingDate: LocalDate?,
    val datePickerVisible: Boolean,
    val timePickerVisible: Boolean,
)

/** Local wall-clock view of a stored instant, derived from its recorded offset only. */
internal fun EventTime.localDateTime(): LocalDateTime =
    Instant.ofEpochMilli(utcEpochMs).atOffset(ZoneOffset.ofTotalSeconds(utcOffsetSeconds)).toLocalDateTime()
