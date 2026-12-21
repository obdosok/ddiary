package com.ddiary.diary

import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007). Both observations return readings ordered by
 * event time ascending, then id; the standard one hides `IMPLAUSIBLE` and soft-deleted rows, the audit one
 * keeps them (docs/specs/0003-core-data.md). [observeReadingsFrom] keeps the standard visibility and returns
 * readings whose instants lie at or after `fromUtcEpochMs`, with no upper bound; [observeManualReadingsFrom]
 * keeps the same visibility and window but returns only manual readings (`source = 'manual'`), feeding
 * History without loading sensor rows. [observeReadingsBetween]
 * keeps the same standard visibility and ordering and returns readings in the half-open window
 * `[fromUtcEpochMs, toUtcEpochMs)` — `fromUtcEpochMs` inclusive, `toUtcEpochMs` exclusive.
 * [observeHasReadingsBefore] reports whether a visible reading from [source] is strictly older than [utcEpochMs];
 * when [source] is `null` it checks any standard-visible reading of any source, the bounded existence read for the
 * chart's empty-state source check.
 * [observeLatestReading] returns the newest standard-visible reading of any source by event time then
 * id descending, or `null` when none; [observeLatestManualReadings] returns the newest [limit]
 * standard-visible manual readings (`source = 'manual'`) in the same descending order.
 * [findActiveById] returns a non-deleted reading regardless of plausibility, and [update] changes an
 * active row's editable fields in place while leaving its provenance untouched (docs/specs/0003-core-data.md).
 * [readAutomaticSamplesBetween] (from [GlucoseSampleReadRepository]) is the one-shot slim read for period
 * analytics.
 * Soft delete and restore come from [RecordActionsRepository].
 * [importBatch] applies a whole batch of source readings/deletions in one transaction:
 * `(source, external_id)` dedup with higher `source_revision` wins, source deletions soft-delete
 * with the source marker, and a user-deleted row is never restored by any import
 * (docs/specs/0003-core-data.md; D135).
 */
interface GlucoseRepository :
    RecordActionsRepository,
    GlucoseHomeReadRepository,
    GlucoseHistoryReadRepository,
    GlucoseSampleReadRepository {
    suspend fun save(reading: GlucoseReading)

    suspend fun importBatch(writes: List<GlucoseImportWrite>): GlucoseImportWriteResult

    suspend fun findActiveById(id: String): GlucoseReading?

    suspend fun update(reading: GlucoseReading)

    fun observeReadings(): Flow<List<GlucoseReading>>

    fun observeAuditReadings(): Flow<List<GlucoseReading>>

    fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>>

    fun observeReadingsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<GlucoseReading>>

    fun observeHasReadingsBefore(source: SourceId? = null, utcEpochMs: Long): Flow<Boolean>

    /**
     * Standard-visible readings of [source] matching a History search: empty unless [filter]
     * matches a glucose type word, since glucose has no other searchable text in EP02a
     * (docs/specs/0004-diary.md).
     */
    fun observeSearchReadings(source: SourceId, filter: HistorySearchFilter): Flow<List<GlucoseReading>>
}
