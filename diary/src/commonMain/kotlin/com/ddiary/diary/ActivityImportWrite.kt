package com.ddiary.diary

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession

/**
 * One write of an activity import transaction: a minute sample, a session, or a source deletion
 * carrying only provenance and batch timestamps (docs/specs/0003-core-data.md table 6).
 */
sealed interface ActivityImportWrite {
    data class Sample(val sample: ActivitySample) : ActivityImportWrite

    data class Session(
        val session: ActivitySession,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
    ) : ActivityImportWrite

    data class SessionDeleted(
        val source: SourceId,
        val externalId: String,
        val sourceRevision: Long?,
        val updatedAtMs: Long,
        val deletedAtMs: Long,
    ) : ActivityImportWrite
}
