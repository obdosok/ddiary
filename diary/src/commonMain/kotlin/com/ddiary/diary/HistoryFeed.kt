package com.ddiary.diary

/**
 * Loaded History feed: local days newest first, with [hasMore] reporting whether an active record
 * exists strictly older than the loaded 7-day pages (docs/specs/ui/0004-history-and-edit.md).
 */
data class HistoryFeed(
    val days: List<HistoryDay>,
    val hasMore: Boolean,
)

internal fun buildHistoryFeed(records: List<HistoryRecord>, hasMore: Boolean): HistoryFeed {
    val sorted = records.sortedWith(
        compareByDescending<HistoryRecord> { it.eventTime.utcEpochMs }
            .thenByDescending { it.id },
    )
    val days = sorted
        .groupBy { it.eventTime.localEpochDay }
        .map { (localEpochDay, dayRecords) -> HistoryDay(localEpochDay, dayRecords) }
        .sortedByDescending { it.localEpochDay }
    return HistoryFeed(days = days, hasMore = hasMore)
}
