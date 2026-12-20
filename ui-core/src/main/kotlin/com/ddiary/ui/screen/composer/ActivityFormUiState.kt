package com.ddiary.ui.screen.composer

import com.ddiary.diary.ActivityInput
import com.ddiary.domain.EventTime
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivitySession
import com.ddiary.domain.activity.ActivityType

internal const val ACTIVITY_DEFAULT_MINUTES = 30
internal const val ACTIVITY_MIN_MINUTES = 1
internal const val ACTIVITY_MAX_MINUTES = 720
internal const val ACTIVITY_NOTE_MAX_LENGTH = 200
internal const val ACTIVITY_DURATION_MAX_DIGITS = 4
internal const val MS_PER_MINUTE = 60_000L
private const val QUARTER_HOUR = 15
private const val THREE_QUARTERS_HOUR = 45
private const val ONE_HOUR = 60
private const val HOUR_AND_HALF = 90
private const val TWO_HOURS = 120
internal val ACTIVITY_DURATION_CHIPS =
    listOf(QUARTER_HOUR, ACTIVITY_DEFAULT_MINUTES, THREE_QUARTERS_HOUR, ONE_HOUR, HOUR_AND_HALF, TWO_HOURS)

/** Immutable state of the Activity form inside the composer sheet; [opening] is the dirty baseline. */
data class ActivityFormUiState(
    val values: ActivityFormValues = ActivityFormValues(),
    val opening: ActivityFormValues = values,
    val isSaving: Boolean = false,
    val saveErrorVisible: Boolean = false,
    val session: ActivitySession? = null,
) {
    fun differsFromOpening(): Boolean = values != opening
}

/** Outcome of checking the form values and the start time against the clock. */
internal sealed interface ActivityValidation {
    data class Valid(val minutes: Int) : ActivityValidation

    data object DurationOutOfRange : ActivityValidation

    data object EndInFuture : ActivityValidation
}

internal fun ActivityFormValues.durationMinutes(): Int? =
    durationText.toIntOrNull()?.takeIf { it in ACTIVITY_MIN_MINUTES..ACTIVITY_MAX_MINUTES }

internal fun ActivityFormValues.validate(start: EventTime, nowUtcEpochMs: Long): ActivityValidation {
    val minutes = durationMinutes() ?: return ActivityValidation.DurationOutOfRange
    val endUtcMs = start.utcEpochMs + minutes * MS_PER_MINUTE
    return if (endUtcMs > nowUtcEpochMs) ActivityValidation.EndInFuture else ActivityValidation.Valid(minutes)
}

internal fun ActivitySession.toInput(): ActivityInput = ActivityInput(
    type = type,
    start = start,
    durationMinutes = ((endUtcMs - start.utcEpochMs) / MS_PER_MINUTE).toInt(),
    intensity = intensity,
    note = note,
)

internal fun ActivitySession.toFormValues(): ActivityFormValues = ActivityFormValues(
    type = type,
    durationText = ((endUtcMs - start.utcEpochMs) / MS_PER_MINUTE).toString(),
    intensity = intensity,
    note = note.orEmpty(),
)

/**
 * The start the time chip resets to: "finished now" on a new Activity form, the anchor on every other
 * form (docs/specs/ui/0018-activity-band-and-manual-activity.md section 2).
 */
internal fun ComposerUiState.defaultStart(): EventTime {
    val anchor = time.anchor
    val minutes = activity.values.durationMinutes()
    return if (selectedTab == ComposerTab.ACTIVITY && editingRecordId == null && minutes != null) {
        anchor.copy(utcEpochMs = anchor.utcEpochMs - minutes * MS_PER_MINUTE)
    } else {
        anchor
    }
}

/** Selects [tab]; while the time is untouched the start follows the tab's default (docs/specs/ui/0018 section 2). */
internal fun ComposerUiState.withTab(tab: ComposerTab): ComposerUiState {
    val next = copy(selectedTab = tab)
    if (next.time.changed || next.time.editing) return next
    val start = next.defaultStart()
    return next.copy(time = next.time.copy(selected = start, opening = start))
}

/** The editor state for a manual session loaded from storage. */
internal fun ComposerUiState.openedForSession(session: ActivitySession, anchor: EventTime): ComposerUiState = copy(
    isOpen = true,
    editingRecordId = session.id,
    selectedTab = ComposerTab.ACTIVITY,
    time = TimeChipState(anchor = anchor, opening = session.start, selected = session.start, editing = true),
    activity = ActivityFormUiState(values = session.toFormValues(), session = session),
)
