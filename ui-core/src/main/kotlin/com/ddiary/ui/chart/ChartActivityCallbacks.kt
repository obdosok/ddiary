package com.ddiary.ui.chart

/**
 * Edit and Delete of a tapped session (UI spec 0018 "Marker menu"); a `null` callback hides its
 * action. Edit is offered for manual sessions only.
 */
data class ChartActivityCallbacks(
    val onEditActivity: ((String) -> Unit)? = null,
    val onDeleteActivity: ((String) -> Unit)? = null,
)
