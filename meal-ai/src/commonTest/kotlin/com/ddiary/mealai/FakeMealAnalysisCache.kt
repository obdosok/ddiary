package com.ddiary.mealai

/** In-memory [MealAnalysisCache] with the adapter's rules: newest 20 kept, same hash replaced, same filters. */
class FakeMealAnalysisCache : MealAnalysisCache {
    private var nextSequence = 0L
    private val rows = mutableListOf<Row>()

    val entries: List<MealAnalysisCacheEntry> get() = rows.map { it.entry }

    override suspend fun find(hash: String): MealAnalysisCacheEntry? =
        rows.firstOrNull { it.entry.hash == hash }?.entry

    override suspend fun put(entry: MealAnalysisCacheEntry) {
        rows.removeAll { it.entry.hash == entry.hash }
        rows += Row(nextSequence++, entry)
        val newestFirst = rows.sortedWith(
            compareByDescending<Row> { it.entry.createdAtMs }.thenByDescending { it.sequence },
        )
        rows.retainAll(newestFirst.take(MealAnalysisCache.MAX_ENTRIES).toSet())
    }

    override suspend fun latestUnsaved(sinceMs: Long): MealAnalysisCacheEntry? =
        rows.filter { it.entry.savedMealId == null && it.entry.createdAtMs >= sinceMs }
            .maxWithOrNull(compareBy<Row> { it.entry.createdAtMs }.thenBy { it.sequence })
            ?.entry

    override suspend fun markSaved(hash: String, mealId: String) {
        val index = rows.indexOfFirst { it.entry.hash == hash }
        if (index >= 0) rows[index] = rows[index].copy(entry = rows[index].entry.copy(savedMealId = mealId))
    }

    private data class Row(val sequence: Long, val entry: MealAnalysisCacheEntry)
}
