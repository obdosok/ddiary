package com.ddiary.diary

import kotlinx.coroutines.flow.Flow

/**
 * Persistence port for remembered NFC smart pens, implemented by `:core:data` (ADR 0007;
 * docs/specs/0004-diary.md section 2, docs/specs/0003-core-data.md item 5b).
 *
 * A forgotten pen is hidden from [find] and [observePens] until [remember] stores it again; doses
 * already imported from it are never touched. [observePens] orders by [RememberedPen.lastReadUtcMs]
 * descending, then serial. [changeInsulin], [forget] and [markRead] affect active pens only: a
 * forgotten pen must be remembered again before it changes.
 */
interface PenRegistry {
    fun observePens(): Flow<List<RememberedPen>>

    suspend fun find(serial: String): RememberedPen?

    /** Inserts a new pen, or replaces model, insulin and last read of an existing or forgotten one. */
    suspend fun remember(pen: RememberedPen)

    suspend fun changeInsulin(serial: String, insulinId: String)

    /** Soft-deletes the pen; it is asked for its insulin again on the next read. */
    suspend fun forget(serial: String)

    suspend fun markRead(serial: String, utcMs: Long)

    /**
     * Per remembered pen, the largest pen relative seconds among its stored doses, user-deleted ones included; a
     * pen without a stored dose is absent. The next read of the pen stops there (spec 0005 section 5).
     */
    suspend fun newestStoredCounters(): Map<String, Long>
}
