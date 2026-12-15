package com.ddiary.diary

/**
 * Insulin import write port mixed into [InsulinRepository]: [importBatch] applies a whole batch of
 * source doses and deletions in one transaction with `(source, external_id)` dedup, higher revision
 * wins, a `source` deletion marker and a user-deleted row never changed by any import
 * (docs/specs/0003-core-data.md; D135).
 */
interface InsulinImportRepository {
    suspend fun importBatch(writes: List<InsulinImportWrite>): InsulinImportWriteResult
}
