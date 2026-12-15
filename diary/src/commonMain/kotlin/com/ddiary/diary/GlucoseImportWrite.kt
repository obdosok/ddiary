package com.ddiary.diary

import com.ddiary.domain.SourceId

/**
 * One revisioned write on the glucose import path: an active reading or a source deletion
 * carrying only provenance and batch timestamps (docs/specs/0003-core-data.md).
 */
sealed interface GlucoseImportWrite {
    data class Active(val reading: GlucoseReading) : GlucoseImportWrite

    data class Deleted(
        val source: SourceId,
        val externalId: String,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
        val deletedAtMs: Long,
    ) : GlucoseImportWrite
}
