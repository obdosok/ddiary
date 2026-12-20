package com.ddiary.ui.screen.composer

import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType

/**
 * Activity-form field actions of the composer sheet: chips, the minutes field and validation
 * against the clock; saving, opening and deleting a session are [saving], [editing] and [deleting]
 * (docs/specs/ui/0018-activity-band-and-manual-activity.md sections 2 and 3).
 */
class ActivityFormController internal constructor(
    private val store: ComposerStateStore,
    private val environment: ActivityFormEnvironment,
    formatTime: (EventTime) -> String,
) {
    val saving = ActivityFormSaveActions(store, environment)
    val editing = ActivityFormEditActions(store, environment)
    val deleting = ActivityFormDeleteActions(store, environment, formatTime)

    fun onTypeSelected(type: ActivityType) {
        updateValues { it.copy(type = type) }
    }

    fun onDurationChipSelected(minutes: Int) {
        setDuration(minutes.toString())
    }

    fun onDurationTextChanged(text: String) {
        setDuration(text.filter(Char::isDigit).take(ACTIVITY_DURATION_MAX_DIGITS))
    }

    fun onIntensitySelected(intensity: ActivityIntensity) {
        updateValues { it.copy(intensity = if (it.intensity == intensity) null else intensity) }
    }

    fun onNoteChanged(note: String) {
        updateValues { it.copy(note = note.take(ACTIVITY_NOTE_MAX_LENGTH)) }
    }

    /** The validation shown under the fields for [state] at the current clock time. */
    internal fun validationOf(state: ComposerUiState): ActivityValidation =
        state.activity.values.validate(state.time.selected, environment.time.nowUtcEpochMs())

    private fun setDuration(text: String) {
        store.update { state ->
            val values = state.activity.values.copy(durationText = text)
            val next = state.copy(activity = state.activity.copy(values = values, saveErrorVisible = false))
            val follows = !next.time.editing && !next.time.changed && values.durationMinutes() != null
            if (!follows) return@update next
            val start = next.defaultStart()
            next.copy(time = next.time.copy(selected = start, opening = start))
        }
    }

    private fun updateValues(transform: (ActivityFormValues) -> ActivityFormValues) {
        store.update {
            it.copy(activity = it.activity.copy(values = transform(it.activity.values), saveErrorVisible = false))
        }
    }
}
