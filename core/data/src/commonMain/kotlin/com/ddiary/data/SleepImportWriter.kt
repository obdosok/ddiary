package com.ddiary.data

import com.ddiary.data.db.SleepQueries
import com.ddiary.diary.SleepImportWrite
import com.ddiary.domain.sleep.SleepSession

/**
 * Applies one sleep import write; the repository runs the whole batch in one transaction
 * (docs/specs/0003-core-data.md table 7). Returns whether a row was written.
 */
internal class SleepImportWriter(private val queries: SleepQueries) {
    fun apply(write: SleepImportWrite): Boolean = when (write) {
        is SleepImportWrite.Session -> applySession(write)
        is SleepImportWrite.SessionDeleted -> applySourceDelete(write)
    }

    private fun applySession(write: SleepImportWrite.Session): Boolean {
        val session = write.session
        val existing = session.externalId?.let {
            queries.selectBySourceAndExternalId(session.source.value, it).executeAsOneOrNull()
        }
        return if (existing == null) {
            queries.insertSession(
                id = session.id,
                timestamp_utc_ms = session.start.utcEpochMs,
                utc_offset_sec = session.start.utcOffsetSeconds.toLong(),
                source = session.source.value,
                external_id = session.externalId,
                source_revision = write.sourceRevision,
                updated_at_ms = write.updatedAtMs,
                end_utc_ms = session.endUtcMs,
            )
            insertStages(session.id, session)
            true
        } else if (existing.deleted_by == DELETED_BY_USER || isStale(existing.source_revision, write.sourceRevision)) {
            false
        } else {
            queries.updateImported(
                timestamp_utc_ms = session.start.utcEpochMs,
                utc_offset_sec = session.start.utcOffsetSeconds.toLong(),
                end_utc_ms = session.endUtcMs,
                source_revision = write.sourceRevision,
                updated_at_ms = write.updatedAtMs,
                id = existing.id,
            )
            queries.deleteStages(existing.id)
            insertStages(existing.id, session)
            true
        }
    }

    private fun insertStages(sessionId: String, session: SleepSession) {
        for (span in session.stages) {
            queries.insertStage(
                session_id = sessionId,
                stage = span.stage.code,
                start_utc_ms = span.startUtcMs,
                end_utc_ms = span.endUtcMs,
            )
        }
    }

    private fun applySourceDelete(write: SleepImportWrite.SessionDeleted): Boolean {
        val existing = queries.selectBySourceAndExternalId(write.source.value, write.externalId)
            .executeAsOneOrNull()
        return if (existing == null || existing.deleted_at_ms != null ||
            isStale(existing.source_revision, write.sourceRevision)
        ) {
            false
        } else {
            queries.applySourceDelete(
                deleted_at_ms = write.deletedAtMs,
                source_revision = write.sourceRevision,
                updated_at_ms = write.updatedAtMs,
                id = existing.id,
            )
            true
        }
    }

    private fun isStale(existingRevision: Long?, incomingRevision: Long?): Boolean =
        existingRevision != null && incomingRevision != null && incomingRevision <= existingRevision

    private companion object {
        const val DELETED_BY_USER = "user"
    }
}
