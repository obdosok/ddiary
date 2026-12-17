package com.ddiary.ui.screen.history

import com.ddiary.ui.component.TimelineRecordKind

data class HistoryRowUi(
    val id: String,
    val kind: TimelineRecordKind,
    val title: String,
    val subtitle: String,
    val eventTimeText: String,
    val isOutOfRange: Boolean = false,
    val editable: Boolean = true,
)
