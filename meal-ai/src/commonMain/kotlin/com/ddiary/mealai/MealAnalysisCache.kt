package com.ddiary.mealai

/**
 * Port for the newest meal-analysis requests (docs/specs/0002-meal-ai.md, `MealAnalysisCache` Port).
 * The composition roots adapt it to `:core:data`'s generic request store, so `:meal-ai` never depends
 * on `:core:data`. Entries hold the validated draft as the app's own JSON, never the provider's raw body.
 */
interface MealAnalysisCache {
    suspend fun find(hash: String): MealAnalysisCacheEntry?

    /** Stores [entry]; the same hash replaces the earlier entry, and only the newest [MAX_ENTRIES] stay. */
    suspend fun put(entry: MealAnalysisCacheEntry)

    /** The newest entry created at or after [sinceMs] that no meal was saved from, or `null`. */
    suspend fun latestUnsaved(sinceMs: Long): MealAnalysisCacheEntry?

    /** Links the entry with [hash] to [mealId]; an unknown hash changes nothing. */
    suspend fun markSaved(hash: String, mealId: String)

    companion object {
        const val MAX_ENTRIES: Int = 20
    }
}
