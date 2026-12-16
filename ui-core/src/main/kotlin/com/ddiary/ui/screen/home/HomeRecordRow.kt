package com.ddiary.ui.screen.home

import com.ddiary.ui.component.TimelineRecordKind

/** One row in the Home latest-records list, already formatted for display. */
data class HomeRecordRow(
    val id: String,
    val valueText: String,
    val unitText: String?,
    val eventTimeText: String,
    val isOutOfRange: Boolean,
    val kind: TimelineRecordKind = TimelineRecordKind.GLUCOSE,
    val subtitleText: String? = null,
    val editable: Boolean = true,
)
