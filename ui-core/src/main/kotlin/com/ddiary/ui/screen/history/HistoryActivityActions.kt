package com.ddiary.ui.screen.history

/**
 * Edit and Delete of an activity session row, forwarded to the composer's activity form and its
 * delete confirmation (docs/specs/ui/0018-activity-band-and-manual-activity.md section 5).
 */
data class HistoryActivityActions(
    val onEdit: (String) -> Unit,
    val onDelete: (String) -> Unit,
)
