package com.ddiary.ui.full.model

import com.ddiary.domain.glucose.DisplayUnit

/**
 * An open dialog. [text] is the weight, ISF, carb factor or peak; [durationText] is the timing duration.
 * [unit] is the display unit the value is typed in.
 */
data class ModelDialogState(
    val target: ModelDialogTarget,
    val unit: DisplayUnit,
    val text: String = "",
    val durationText: String = "",
    val error: ModelFieldError? = null,
    val durationError: ModelFieldError? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    /** The typed text and exact value the dialog opened with: saving them unchanged stores the exact value. */
    val openingText: String = "",
    val openingMgDl: Double? = null,
)
