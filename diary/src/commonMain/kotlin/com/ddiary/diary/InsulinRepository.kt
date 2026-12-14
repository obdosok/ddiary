package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits

/**
 * Persistence port implemented by `:core:data` (ADR 0007). [findDuplicateInWindow] returns the
 * nearest active manual or NFC dose with the same category and dose whose event time is inside
 * the inclusive range, or `null` when there is none (docs/specs/0003-core-data.md).
 */
interface InsulinRepository {
    suspend fun save(record: InsulinRecord)

    suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord?
}
