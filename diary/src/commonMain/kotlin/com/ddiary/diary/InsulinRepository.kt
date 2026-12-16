package com.ddiary.diary

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import kotlinx.coroutines.flow.Flow

/**
 * Persistence port implemented by `:core:data` (ADR 0007). [findDuplicateInWindow] returns the
 * nearest active manual or NFC dose with the same category and dose whose event time is inside
 * the inclusive range, or `null` when there is none; [latestInsulinIdOf] returns the insulin of
 * the given type used most recently by an active, non-air-shot dose, or `null` when there is none.
 * [observeVisibleDoses] returns active, non-air-shot doses ordered by event time ascending, then
 * id. [observeDosesFrom] keeps air shots and hides only soft-deleted rows, returning doses whose
 * instants lie at or after `fromUtcEpochMs`, with no upper bound; [observeDosesBetween] keeps the
 * same visibility and ordering for the half-open window `[fromUtcEpochMs, toUtcEpochMs)` (from
 * inclusive, to exclusive) via [InsulinRangeReadRepository]; [observeHasDosesBefore] reports
 * whether an active dose (air shots included) is strictly older than [utcEpochMs].
 * [observeLatestVisibleDoses] returns the newest [limit] active, non-air-shot doses in event time
 * then id descending order; [observeVisibleDosesSince] returns active, non-air-shot doses at or
 * after `fromUtcEpochMs` ordered by event time then id ascending.
 * [findActiveById] returns a non-deleted dose regardless of air-shot status, and [update] changes an
 * active row's editable fields in place while leaving its provenance untouched. Soft delete and
 * restore come from [RecordActionsRepository], and the batch import comes from
 * [InsulinImportRepository].
 * [isInsulinUsed] reports whether any non-deleted dose, air shots included, references the insulin
 * (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
interface InsulinRepository :
    RecordActionsRepository,
    InsulinImportRepository,
    InsulinRangeReadRepository,
    InsulinHomeReadRepository {
    suspend fun save(record: InsulinRecord)

    suspend fun findActiveById(id: String): InsulinRecord?

    suspend fun update(record: InsulinRecord)

    fun observeVisibleDoses(): Flow<List<InsulinRecord>>

    fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>>

    fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean>

    /**
     * Active doses (air shots kept, soft-deleted hidden) matching a History search by category
     * word, catalog insulin name, or injection site name (docs/specs/0004-diary.md).
     */
    fun observeSearchDoses(filter: HistorySearchFilter): Flow<List<InsulinRecord>>

    suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord?

    suspend fun latestInsulinIdOf(category: InsulinCategory): String?

    suspend fun isInsulinUsed(insulinId: String): Boolean
}
