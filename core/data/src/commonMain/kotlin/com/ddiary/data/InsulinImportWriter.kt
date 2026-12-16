package com.ddiary.data

import com.ddiary.data.db.InsulinDoseQueries
import com.ddiary.diary.InsulinImportWrite
import com.ddiary.diary.InsulinRecord

/**
 * Applies one revisioned insulin import write against the dose table; the repository runs the
 * batch in a single transaction (docs/specs/0003-core-data.md; D135).
 */
internal class InsulinImportWriter(private val queries: InsulinDoseQueries) {
    fun apply(write: InsulinImportWrite): Boolean = when (write) {
        is InsulinImportWrite.Active -> applyActive(write.record)
        is InsulinImportWrite.Deleted -> applySourceDelete(write)
    }

    private fun insertRecord(record: InsulinRecord, externalId: String?): Boolean {
        queries.insert(
            id = record.id,
            insulin_id = record.insulinId,
            dose_units = record.dose.units,
            timestamp_utc_ms = record.eventTime.utcEpochMs,
            utc_offset_sec = record.eventTime.utcOffsetSeconds.toLong(),
            injection_site = record.injectionSite?.value,
            injection_side = record.injectionSide?.name,
            is_air_shot = if (record.isAirShot) 1L else 0L,
            source = record.source.value,
            external_id = externalId,
            source_revision = record.sourceRevision,
            updated_at_ms = record.updatedAtMs,
            deleted_at_ms = null,
        )
        return true
    }

    private fun applyActive(record: InsulinRecord): Boolean {
        val externalId = record.externalId
        return if (externalId == null) {
            insertRecord(record, externalId = null)
        } else {
            applyActiveByExternalId(record, externalId)
        }
    }

    private fun applyActiveByExternalId(record: InsulinRecord, externalId: String): Boolean {
        val existing = queries.selectBySourceAndExternalId(
            source = record.source.value,
            external_id = externalId,
        ).executeAsOneOrNull()
        val revision = record.sourceRevision
        return if (existing == null) {
            insertRecord(record, externalId)
        } else if (isIgnored(existing.deleted_by, existing.source_revision, revision)) {
            false
        } else {
            queries.updateImported(
                insulin_id = record.insulinId,
                dose_units = record.dose.units,
                timestamp_utc_ms = record.eventTime.utcEpochMs,
                utc_offset_sec = record.eventTime.utcOffsetSeconds.toLong(),
                injection_site = record.injectionSite?.value,
                injection_side = record.injectionSide?.name,
                is_air_shot = if (record.isAirShot) 1L else 0L,
                source_revision = revision,
                updated_at_ms = record.updatedAtMs,
                id = existing.id,
            )
            true
        }
    }

    private fun applySourceDelete(write: InsulinImportWrite.Deleted): Boolean {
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
