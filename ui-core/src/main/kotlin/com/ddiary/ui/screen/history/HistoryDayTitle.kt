package com.ddiary.ui.screen.history

sealed interface HistoryDayTitle {
    data object Today : HistoryDayTitle
    data object Yesterday : HistoryDayTitle
    data class Date(val text: String) : HistoryDayTitle
}
