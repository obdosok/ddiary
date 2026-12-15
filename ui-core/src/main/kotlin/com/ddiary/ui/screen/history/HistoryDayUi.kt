package com.ddiary.ui.screen.history

data class HistoryDayUi(
    val localEpochDay: Long,
    val title: HistoryDayTitle,
    val rows: List<HistoryRowUi>,
)
