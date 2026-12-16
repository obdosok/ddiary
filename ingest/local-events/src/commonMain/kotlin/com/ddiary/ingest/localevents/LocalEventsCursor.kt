package com.ddiary.ingest.localevents

/**
 * Cursor state of the local companion events API: the last seen `seq` and the pinned
 * producer installation. A null cursor is the only unpinned state.
 * See docs/specs/0005-ingestion-and-platform.md and ADR 0005.
 */
data class LocalEventsCursor(
    val after: Long,
    val pinnedSourceId: String,
) {
    init {
        require(pinnedSourceId.isNotBlank()) { "pinnedSourceId must not be blank" }
    }
}
