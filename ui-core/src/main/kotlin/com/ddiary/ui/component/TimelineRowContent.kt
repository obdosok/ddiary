package com.ddiary.ui.component

/**
 * One row for Home's latest records and History (UI spec 0013, UI spec 0004): glyph, title (with
 * optional separate unit for Home), optional subtitle, neutral out-of-range marker, trailing time.
 */
data class TimelineRowContent(
    val kind: TimelineRecordKind,
    val title: String,
    val eventTimeText: String,
    val unitText: String? = null,
    val subtitleText: String? = null,
    val isOutOfRange: Boolean = false,
)
