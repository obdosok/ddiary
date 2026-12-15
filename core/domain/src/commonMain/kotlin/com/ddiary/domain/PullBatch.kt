package com.ddiary.domain

/** One page returned by a [PullSource]: source-neutral events, the next cursor and whether more pages follow. */
data class PullBatch<C>(
    val events: List<SourceEvent>,
    val nextCursor: C?,
    val hasMore: Boolean,
)
