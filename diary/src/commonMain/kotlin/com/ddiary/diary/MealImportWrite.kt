package com.ddiary.diary

import com.ddiary.domain.SourceId

/**
 * One revisioned write on the meal import path: an active meal or a source deletion carrying only
 * provenance and batch timestamps (docs/specs/0003-core-data.md).
 */
sealed interface MealImportWrite {
    data class Active(val reading: MealReading) : MealImportWrite

    data class Deleted(
        val source: SourceId,
        val externalId: String,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
        val deletedAtMs: Long,
    ) : MealImportWrite
}
