package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007). Both observations return readings ordered by
 * event time ascending, then id; the standard one hides `IMPLAUSIBLE` and soft-deleted rows, the audit one
 * keeps them (docs/specs/0003-core-data.md). The range observation keeps the standard visibility and returns
 * readings whose instants lie in `[fromUtcEpochMs, toUtcEpochMs)`. [observeHasReadingsBefore] reports whether
 * a visible reading from [source] is strictly older than [utcEpochMs]. Soft delete and revision-aware upserts
 * arrive with ingestion (T03.4, EP03); this port saves one complete reading at a time.
 */
interface GlucoseRepository {
    suspend fun save(reading: GlucoseReading)

    fun observeReadings(): Flow<List<GlucoseReading>>

    fun observeAuditReadings(): Flow<List<GlucoseReading>>

    fun observeReadingsInRange(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>>

    fun observeHasReadingsBefore(source: SourceId, utcEpochMs: Long): Flow<Boolean>
}
