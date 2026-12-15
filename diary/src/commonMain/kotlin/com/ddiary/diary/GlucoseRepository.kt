package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007). Both observations return readings ordered by
 * event time ascending, then id; the standard one hides `IMPLAUSIBLE` and soft-deleted rows, the audit one
 * keeps them (docs/specs/0003-core-data.md). [observeReadingsFrom] keeps the standard visibility and returns
 * readings whose instants lie at or after `fromUtcEpochMs`, with no upper bound. [observeHasReadingsBefore]
 * reports whether a visible reading from [source] is strictly older than [utcEpochMs].
 * [findActiveById] returns a non-deleted reading regardless of plausibility, and [update] changes an
 * active row's editable fields in place while leaving its provenance untouched (docs/specs/0003-core-data.md).
 * Soft delete and revision-aware upserts arrive with ingestion (T03.4, EP03); this port saves one
 * complete reading at a time.
 */
interface GlucoseRepository {
    suspend fun save(reading: GlucoseReading)

    suspend fun findActiveById(id: String): GlucoseReading? =
        throw UnsupportedOperationException("findActiveById is not implemented")

    suspend fun update(reading: GlucoseReading): Unit =
        throw UnsupportedOperationException("update is not implemented")

    fun observeReadings(): Flow<List<GlucoseReading>>

    fun observeAuditReadings(): Flow<List<GlucoseReading>>

    fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>>

    fun observeHasReadingsBefore(source: SourceId, utcEpochMs: Long): Flow<Boolean>
}
