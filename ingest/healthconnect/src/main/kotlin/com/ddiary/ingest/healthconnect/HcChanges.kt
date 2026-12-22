package com.ddiary.ingest.healthconnect

/** One page of `getChanges` for a single record type. */
data class HcChanges(
    val nextToken: String,
    val hasMore: Boolean,
    val tokenExpired: Boolean = false,
    val upsertedSpans: List<HcSpan> = emptyList(),
    val upsertedSessions: List<HcSession> = emptyList(),
    val upsertedSleep: List<HcSleepSession> = emptyList(),
    val deletedIds: List<String> = emptyList(),
)
