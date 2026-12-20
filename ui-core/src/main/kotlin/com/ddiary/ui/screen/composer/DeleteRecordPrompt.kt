package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.insulin.InsulinCategory

/**
 * Content of the delete confirmation dialog, resolved from the stored record so the wording names
 * what is deleted and its provenance (docs/specs/ui/0004-history-and-edit.md section 4; D135).
 */
sealed interface DeleteRecordPrompt {
    val timeText: String
    val source: SourceId

    data class Glucose(
        val valueText: String,
        override val timeText: String,
        override val source: SourceId,
    ) : DeleteRecordPrompt

    data class Insulin(
        val category: InsulinCategory,
        val doseText: String,
        override val timeText: String,
        override val source: SourceId,
    ) : DeleteRecordPrompt

    /** An activity session; one from another source is only hidden here (docs/spec.md 4.3). */
    data class Activity(
        val type: ActivityType,
        val minutes: Int,
        override val timeText: String,
        override val source: SourceId,
    ) : DeleteRecordPrompt

    data class Meal(
        val carbsText: String?,
        override val timeText: String,
        override val source: SourceId,
    ) : DeleteRecordPrompt
}
