package com.ddiary.data

import com.ddiary.data.db.GlucoseReadingQueries
import com.ddiary.diary.GlucoseImportWrite
import com.ddiary.diary.GlucoseReading

/**
 * Applies one revisioned glucose import write against the glucose table; the repository runs the
 * batch in a single transaction (docs/specs/0003-core-data.md; D135).
 */
internal class GlucoseImportWriter(private val queries: GlucoseReadingQueries) {
    fun apply(write: GlucoseImportWrite): Boolean = when (write) {
        is GlucoseImportWrite.Active -> applyActive(write.reading)
        is GlucoseImportWrite.Deleted -> applySourceDelete(write)
    }

    fun insertReading(reading: GlucoseReading, externalId: String?): Boolean {
        queries.insert(
            id = reading.id,
            timestamp_utc_ms = reading.eventTime.utcEpochMs,
            utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
            mg_dl = reading.value.mgDl,
            plausibility_status = reading.status.name,
            source = reading.source.value,
            external_id = externalId,
            source_revision = reading.sourceRevision,
            source_channel = reading.sourceChannel,
            source_delta_mg_dl = null,
            source_trend = null,
            updated_at_ms = reading.updatedAtMs,
            deleted_at_ms = null,
            deleted_by = null,
        )
        return true
    }

    private fun applyActive(reading: GlucoseReading): Boolean {
        val externalId = reading.externalId
        return if (externalId == null) {
            insertReading(reading, externalId = null)
        } else {
            applyActiveByExternalId(reading, externalId)
        }
    }

    private fun applyActiveByExternalId(reading: GlucoseReading, externalId: String): Boolean {
        val existing = queries.selectBySourceAndExternalId(
            source = reading.source.value,
            external_id = externalId,
        ).executeAsOneOrNull()
        val revision = reading.sourceRevision
        return if (existing == null) {
            insertReading(reading, externalId)
        } else if (isIgnored(existing.deleted_by, existing.source_revision, revision)) {
            false
        } else {
            queries.updateImported(
                timestamp_utc_ms = reading.eventTime.utcEpochMs,
                utc_offset_sec = reading.eventTime.utcOffsetSeconds.toLong(),
                mg_dl = reading.value.mgDl,
                plausibility_status = reading.status.name,
                source_revision = revision,
                source_channel = reading.sourceChannel,
                updated_at_ms = reading.updatedAtMs,
                id = existing.id,
            )
            true
        }
    }

    private fun applySourceDelete(write: GlucoseImportWrite.Deleted): Boolean {
        val existing = queries.selectBySourceAndExternalId(
            source = write.source.value,
            external_id = write.externalId,
        ).executeAsOneOrNull()
        val revision = write.sourceRevision
        return if (existing == null || isIgnored(existing.deleted_by, existing.source_revision, revision)) {
            false
        } else {
            queries.applySourceDelete(
                deleted_at_ms = write.deletedAtMs,
                source_revision = revision,
                updated_at_ms = write.updatedAtMs,
                id = existing.id,
            )
            true
        }
    }

    private fun isIgnored(deletedBy: String?, existingRevision: Long?, incomingRevision: Long?): Boolean =
        deletedBy == DELETED_BY_USER ||
            incomingRevision == null ||
            (existingRevision != null && incomingRevision <= existingRevision)

    private companion object {
        const val DELETED_BY_USER = "user"
    }
}
