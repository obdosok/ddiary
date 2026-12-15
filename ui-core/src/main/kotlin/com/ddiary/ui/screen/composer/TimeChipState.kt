package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Time chip state of a new record and of the editor: offsets add up from the selected time, a
 * future instant is clamped to now, and editor shifts keep the record's offset and opening time
 * (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
data class TimeChipState(
    val anchor: EventTime,
    val opening: EventTime,
    val selected: EventTime,
    val changed: Boolean = false,
    val futureClamped: Boolean = false,
    val pendingDate: LocalDate? = null,
    val datePickerVisible: Boolean = false,
    val timePickerVisible: Boolean = false,
    val editing: Boolean = false,
)

/** Local wall-clock view of a stored instant, derived from its recorded offset only. */
internal fun EventTime.localDateTime(): LocalDateTime =
    Instant.ofEpochMilli(utcEpochMs).atOffset(ZoneOffset.ofTotalSeconds(utcOffsetSeconds)).toLocalDateTime()
