package com.ddiary.ui.screen.composer

import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Time-chip actions of a new record: cumulative earlier offsets, picker flow, and clamping a picked
 * future instant to now (docs/specs/ui/0013-home-and-app-shell.md section 2).
 */
class TimeChipController internal constructor(
    private val store: ComposerStateStore,
    private val time: ManualGlucoseTime,
) {
    fun onNowClicked() {
        updateTime { it.copy(selected = it.anchor, changed = false, futureClamped = false, pendingDate = null) }
    }

    fun onEarlierClicked(minutes: Int) {
        val selectedLocal = store.current().time.selected.localDateTime()
        selectLocal(selectedLocal.minusMinutes(minutes.toLong()))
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
