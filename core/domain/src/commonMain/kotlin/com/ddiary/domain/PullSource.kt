package com.ddiary.domain

/**
 * Cursor-based source port emitting source-neutral events for the `:diary` ingestion router
 * (docs/specs/0001-core-domain.md).
 */
interface PullSource<C> {
    suspend fun fetchSince(cursor: C?): PullResult<C>
}
