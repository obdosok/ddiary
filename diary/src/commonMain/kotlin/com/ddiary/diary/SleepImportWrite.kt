package com.ddiary.diary

import com.ddiary.domain.SourceId
import com.ddiary.domain.sleep.SleepSession

/**
 * One write of a sleep import transaction: a session or a source deletion carrying only
 * provenance and batch timestamps (docs/specs/0003-core-data.md table 7).
 */
sealed interface SleepImportWrite {
    data class Session(
        val session: SleepSession,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
    ) : SleepImportWrite

    data class SessionDeleted(
        val source: SourceId,
        val externalId: String,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
        val deletedAtMs: Long,
    ) : SleepImportWrite
}
