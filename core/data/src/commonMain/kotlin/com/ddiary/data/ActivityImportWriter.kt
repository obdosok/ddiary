package com.ddiary.data

import com.ddiary.data.db.ActivityQueries
import com.ddiary.diary.ActivityImportWrite
import com.ddiary.domain.activity.ActivitySample
import com.ddiary.domain.activity.ActivitySession

/**
 * Applies one activity import write; the repository runs the whole batch in one transaction
 * (docs/specs/0003-core-data.md table 6). Returns whether a row was written.
 */
internal class ActivityImportWriter(
    private val queries: ActivityQueries,
    private val nowMs: () -> Long,
) {
    fun apply(write: ActivityImportWrite): Boolean = when (write) {
        is ActivityImportWrite.Sample -> {
            insertSample(write.sample)
            true
        }
        is ActivityImportWrite.Session -> applySession(write)
        is ActivityImportWrite.SessionDeleted -> applySourceDelete(write)
    }

    fun insertSession(session: ActivitySession, sourceRevision: Long?, updatedAtMs: Long) {
        queries.insertSession(
            id = session.id,
            timestamp_utc_ms = session.start.utcEpochMs,
            utc_offset_sec = session.start.utcOffsetSeconds.toLong(),
            source = session.source.value,
            external_id = session.externalId,
            source_revision = sourceRevision,
            updated_at_ms = updatedAtMs,
            end_utc_ms = session.endUtcMs,
            type = session.type.code,
            intensity = session.intensity?.code,
            note = session.note,
        )
    }

    private fun insertSample(sample: ActivitySample) {
        val minute = sample.minuteStart.utcEpochMs
        queries.insertSample(
            id = "${sample.source.value}:${sample.metric.code}:$minute",
            timestamp_utc_ms = minute,
            utc_offset_sec = sample.minuteStart.utcOffsetSeconds.toLong(),
            source = sample.source.value,
            updated_at_ms = nowMs(),
            metric = sample.metric.code,
            value = sample.value,
            source_channel = sample.sourceChannel,
        )
    }

    private fun applySession(write: ActivityImportWrite.Session): Boolean {
        val session = write.session
        val externalId = session.externalId
        val existing = externalId?.let {
            queries.selectBySourceAndExternalId(session.source.value, it).executeAsOneOrNull()
        }
        return if (existing == null) {
            insertSession(session, write.sourceRevision, write.updatedAtMs)
            true
        } else if (existing.deleted_by == DELETED_BY_USER || isStale(existing.source_revision, write.sourceRevision)) {
            false
        } else {
            queries.updateImported(
                timestamp_utc_ms = session.start.utcEpochMs,
                utc_offset_sec = session.start.utcOffsetSeconds.toLong(),
                end_utc_ms = session.endUtcMs,
                type = session.type.code,
                intensity = session.intensity?.code,
                note = session.note,
                source_revision = write.sourceRevision,
                updated_at_ms = write.updatedAtMs,
                id = existing.id,
            )
            true
        }
    }

    private fun applySourceDelete(write: ActivityImportWrite.SessionDeleted): Boolean {
        val existing = queries.selectBySourceAndExternalId(write.source.value, write.externalId)
            .executeAsOneOrNull()
        val ignored = existing == null || existing.deleted_at_ms != null ||
            isStale(existing.source_revision, write.sourceRevision)
        return if (existing == null || ignored) {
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
