package com.ddiary.ui.chart

/** Record opened by a marker tap: its kind and stored record id (UI spec 0006 section 2). */
data class ChartRecordRef(
    val kind: ChartRecordKind,
    val id: String,
)
