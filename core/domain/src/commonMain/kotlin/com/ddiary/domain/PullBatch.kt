package com.ddiary.domain

/**
 * One page returned by a [PullSource]: source-neutral events, the next cursor,
 * whether more pages follow and how many events were skipped.
 */
data class PullBatch<C>(
    val events: List<SourceEvent>,
    val nextCursor: C?,
    val hasMore: Boolean,
    val skipped: Int = 0,
)
