package com.ddiary.data

/**
 * Generic store for the newest [MAX_ENTRIES] LLM requests (docs/specs/0003-core-data.md item 5). It holds
 * plain strings and numbers only, so `:core:data` stays free of meal and LLM types; the composition roots
 * adapt it to `:meal-ai`'s `MealAnalysisCache`.
 */
interface RequestCacheRepository {
    /**
     * Stores [entry]; an existing row with the same hash is replaced (newest wins) and rows beyond the
     * newest [MAX_ENTRIES] are deleted in the same transaction.
     */
    suspend fun insert(entry: RequestCacheEntry)

    suspend fun findByHash(requestHash: String): RequestCacheEntry?

    /** The newest entry created at or after [sinceMs] that no meal was saved from, or `null`. */
    suspend fun latestUnsavedSince(sinceMs: Long): RequestCacheEntry?

    /** Links the entry with [requestHash] to [mealId]; an unknown hash changes nothing. */
    suspend fun markSaved(requestHash: String, mealId: String)

    companion object {
        const val MAX_ENTRIES: Long = 20
    }
}
