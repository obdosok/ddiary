package com.ddiary.diary

import com.ddiary.domain.SourceId

/**
 * One revisioned write on the insulin import path: an active dose or a source deletion carrying
 * only provenance and batch timestamps (docs/specs/0003-core-data.md).
 */
sealed interface InsulinImportWrite {
    data class Active(val record: InsulinRecord) : InsulinImportWrite

    data class Deleted(
        val source: SourceId,
        val externalId: String,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
        val deletedAtMs: Long,
    ) : InsulinImportWrite
}
