package com.ddiary.ui.screen.history

import com.ddiary.domain.EventTime

/**
 * Edit and Delete of an activity session row, forwarded to the composer's activity form and its
 * delete confirmation (docs/specs/ui/0018-activity-band-and-manual-activity.md section 5).
 */
data class HistoryActivityActions(
    val onEdit: (String) -> Unit,
    val onDelete: (String) -> Unit,
    /** Opens Home with the chart focused on the session start; the details of an imported session offer it. */
    val onShowOnChart: (EventTime) -> Unit,
)
