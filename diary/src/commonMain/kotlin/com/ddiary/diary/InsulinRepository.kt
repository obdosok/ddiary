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
 * instants lie at or after `fromUtcEpochMs`, with no upper bound; [observeHasDosesBefore] reports
 * whether an active dose (air shots included) is strictly older than [utcEpochMs].
 * [findActiveById] returns a non-deleted dose regardless of air-shot status, and [update] changes an
 * active row's editable fields in place while leaving its provenance untouched
 * (docs/specs/0003-core-data.md, docs/specs/0004-diary.md).
 */
interface InsulinRepository {
    suspend fun save(record: InsulinRecord)

    suspend fun findActiveById(id: String): InsulinRecord? =
        throw UnsupportedOperationException("findActiveById is not implemented")

    suspend fun update(record: InsulinRecord): Unit =
        throw UnsupportedOperationException("update is not implemented")

    fun observeVisibleDoses(): Flow<List<InsulinRecord>>

    fun observeDosesFrom(fromUtcEpochMs: Long): Flow<List<InsulinRecord>>

    fun observeHasDosesBefore(utcEpochMs: Long): Flow<Boolean>

    suspend fun findDuplicateInWindow(
        category: InsulinCategory,
        dose: InsulinUnits,
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
        anchorUtcEpochMs: Long,
    ): InsulinRecord?

    suspend fun latestInsulinIdOf(category: InsulinCategory): String?
}
