package com.ddiary.diary

/**
 * History records sharing one local day derived from each record's own UTC offset
 * (docs/specs/ui/0004-history-and-edit.md).
 */
data class HistoryDay(
    val localEpochDay: Long,
    val records: List<HistoryRecord>,
)
