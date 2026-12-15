package com.ddiary.ui.screen.home

/** One row in the Home latest-records list, already formatted for display. */
data class HomeRecordRow(
    val id: String,
    val valueText: String,
    val unitText: String,
    val eventTimeText: String,
    val isOutOfRange: Boolean,
    val kind: HomeRecordKind = HomeRecordKind.GLUCOSE,
)
