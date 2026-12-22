package com.ddiary.ui.screen.composer

import com.ddiary.diary.ShiftRecordTimeUseCase
import com.ddiary.domain.DomainError
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Time-chip actions of a new record and of the editor: cumulative offsets, picker flow, clamping
 * a picked or shifted future instant to now, and editor shifts that keep the record's UTC offset
 * (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
class TimeChipController internal constructor(
    private val store: ComposerStateStore,
    private val time: ManualGlucoseTime,
    private val shiftRecordTime: ShiftRecordTimeUseCase,
) {
    fun onNowClicked() {
        val start = store.current().defaultStart()
        updateTime {
            it.copy(
                selected = start,
                opening = if (it.editing) it.opening else start,
                changed = false,
                futureClamped = false,
                pendingDate = null,
            )
        }
    }

    fun onEarlierClicked(minutes: Int) = onLaterClicked(-minutes)

    /** A new record moves in the device's local time like the picker; a record being edited keeps its own offset. */
    fun onLaterClicked(minutes: Int) {
        val current = store.current().time
        if (!current.editing) {
            selectLocal(current.selected.localDateTime().plusMinutes(minutes.toLong()))
            return
        }
        val shifted = try {
            shiftRecordTime.shift(current.selected, minutes)
        } catch (error: DomainError.Validation) {
            if (error.field != DomainError.Field.EVENT_TIME) throw error
            updateTime {
                it.copy(
                    selected = time.nowEventTime().copy(utcOffsetSeconds = current.selected.utcOffsetSeconds),
                    changed = true,
                    futureClamped = true,
                    pendingDate = null,
                    datePickerVisible = false,
                    timePickerVisible = false,
                )
            }
            return
        }
        updateTime {
            it.copy(
                selected = shifted,
                changed = true,
                futureClamped = false,
                pendingDate = null,
                datePickerVisible = false,
                timePickerVisible = false,
            )
        }
    }

    fun onTimeChipClicked() {
        updateTime { it.copy(datePickerVisible = true) }
    }

    fun onDateSelected(date: LocalDate) {
        updateTime { it.copy(pendingDate = date, datePickerVisible = false, timePickerVisible = true) }
    }

    fun onTimeSelected(localTime: LocalTime) {
        val timeState = store.current().time
        val date = timeState.pendingDate ?: timeState.selected.localDateTime().toLocalDate()
        selectLocal(LocalDateTime.of(date, localTime))
    }

    fun onDatePickerVisibilityChanged(visible: Boolean) {
        updateTime { it.copy(datePickerVisible = visible, pendingDate = if (visible) it.pendingDate else null) }
    }

    fun onTimePickerVisibilityChanged(visible: Boolean) {
        updateTime { it.copy(timePickerVisible = visible, pendingDate = if (visible) it.pendingDate else null) }
    }

    private fun selectLocal(selectedLocalDateTime: LocalDateTime) {
        val candidate = time.toEventTime(selectedLocalDateTime)
        val now = time.nowEventTime()
        val clamped = candidate.utcEpochMs > now.utcEpochMs
        updateTime {
            it.copy(
                selected = if (clamped) now else candidate,
                changed = true,
                futureClamped = clamped,
                pendingDate = null,
                datePickerVisible = false,
                timePickerVisible = false,
            )
        }
    }

    private fun updateTime(transform: (TimeChipState) -> TimeChipState) {
        store.update { it.copy(time = transform(it.time)) }
    }
}
