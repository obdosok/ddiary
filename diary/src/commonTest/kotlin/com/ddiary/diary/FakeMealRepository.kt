package com.ddiary.diary

import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeMealRepository : MealRepository {
    val importBatches = mutableListOf<List<MealImportWrite>>()
    val inserted = mutableListOf<MealReading>()
    val updated = mutableListOf<MealReading>()
    val softDeleteCalls = mutableListOf<Pair<String, Long>>()
    val restoreCalls = mutableListOf<String>()
    val userDeletedIds = mutableSetOf<String>()
    var failure: Throwable? = null
    var updateFailure: Throwable? = null
    val searchMealCalls = mutableListOf<Pair<String, Int>>()
    val searchComponentCalls = mutableListOf<Pair<String, Int>>()
    val matchingQueries = mutableListOf<String>()
    private val rows = MutableStateFlow<List<Stored>>(emptyList())

    val activeMeals: List<MealReading>
        get() = rows.value.filter { it.deletedBy == null }.map { it.reading }

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult {
        failure?.let { throw it }
        importBatches += writes
        var current = rows.value
        var written = 0
        var ignored = 0
        for (write in writes) {
            val (next, applied) = when (write) {
                is MealImportWrite.Active -> applyActive(current, write.reading)
                is MealImportWrite.Deleted -> applySourceDelete(current, write)
            }
            current = next
            if (applied) written++ else ignored++
        }
        rows.value = current
        return MealImportWriteResult(written = written, ignored = ignored)
    }

    override suspend fun insertManual(reading: MealReading) {
        failure?.let { throw it }
        inserted += reading
        rows.value = rows.value + Stored(reading)
    }

    override suspend fun findActiveById(id: String): MealReading? {
        failure?.let { throw it }
        return rows.value.lastOrNull { it.reading.id == id && it.deletedBy == null }?.reading
    }

    override suspend fun update(reading: MealReading): Boolean {
        failure?.let { throw it }
        updateFailure?.let { throw it }
        if (rows.value.none { it.reading.id == reading.id && it.deletedBy == null }) return false
        updated += reading
        rows.value = rows.value.map { stored ->
            if (stored.reading.id == reading.id && stored.deletedBy == null) {
                stored.copy(reading = reading)
            } else {
                stored
            }
        }
        return true
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        failure?.let { throw it }
        softDeleteCalls += id to deletedAtMs
        val index = rows.value.indexOfLast { it.reading.id == id && it.deletedBy == null }
        if (index == -1) return false
        val next = rows.value.toMutableList()
        next[index] = next[index].copy(deletedBy = DELETED_BY_USER)
        rows.value = next
        userDeletedIds += id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        failure?.let { throw it }
        restoreCalls += id
        val index = rows.value.indexOfLast { it.reading.id == id && it.deletedBy != null }
        if (index == -1) return false
        val next = rows.value.toMutableList()
        next[index] = next[index].copy(deletedBy = null)
        rows.value = next
        userDeletedIds -= id
        return true
    }

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        rows.map { list ->
            list.filter { stored ->
                stored.deletedBy == null &&
                    stored.reading.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs
            }
                .map { it.reading }
                .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> =
        rows.map { list ->
            list.any { stored -> stored.deletedBy == null && stored.reading.eventTime.utcEpochMs < utcEpochMs }
        }

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> =
        rows.map { list ->
            list.filter { stored -> stored.deletedBy == null }
                .map { it.reading }
                .sortedWith(
                    compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
                )
                .take(limit.toInt())
        }

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> {
        failure?.let { throw it }
        searchMealCalls += query to limit
        val normalized = query.lowercase()
        return rows.value
            .filter { stored -> stored.deletedBy == null }
            .map { it.reading }
            .filter { reading ->
                (reading.meal.components.isNotEmpty() || reading.meal.reportedCarbsGrams != null ||
                    reading.meal.source == SourceId.MANUAL && reading.meal.text.isNotBlank()) &&
                    searchKey(reading).contains(normalized)
            }
            .sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            )
            .take(limit)
    }

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> {
        failure?.let { throw it }
        searchComponentCalls += query to limit
        val normalized = query.lowercase()
        return rows.value
            .filter { stored -> stored.deletedBy == null }
            .map { it.reading }
            .sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            )
            .flatMap { it.meal.components }
            .filter { component ->
                val key = component.name.trim().lowercase()
                normalized.isEmpty() || key.contains(normalized)
            }
            .distinctBy { it.name.trim().lowercase() }
            .take(limit)
    }

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> {
        matchingQueries += query
        val normalized = query.lowercase()
        return rows.map { list ->
            list.filter { stored ->
                stored.deletedBy == null &&
                    (normalized.isEmpty() || searchKey(stored.reading).contains(normalized))
            }
                .map { it.reading }
                .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    private fun searchKey(reading: MealReading): String =
        (reading.meal.text + " " + reading.meal.components.joinToString(" ") { it.name })
            .trim()
            .lowercase()

    fun emitMeals(meals: List<MealReading>) {
        rows.value = meals.map { Stored(it) }
        userDeletedIds.clear()
    }

    fun markDeletedByUser(id: String) {
        rows.value = rows.value.map { stored ->
            if (stored.reading.id == id) stored.copy(deletedBy = DELETED_BY_USER) else stored
        }
        userDeletedIds += id
    }

    private fun applyActive(rows: List<Stored>, reading: MealReading): Pair<List<Stored>, Boolean> {
        val externalId = reading.externalId
        val index = if (externalId == null) {
            -1
        } else {
            rows.indexOfLast { stored ->
                stored.reading.source == reading.source && stored.reading.externalId == externalId
            }
        }
        return when {
            index == -1 -> (rows + Stored(reading)) to true
            isIgnored(rows[index], reading.sourceRevision) -> rows to false
            else -> {
                val next = rows.toMutableList()
                next[index] = Stored(reading.copy(id = rows[index].reading.id))
                next to true
            }
        }
    }

    private fun applySourceDelete(rows: List<Stored>, write: MealImportWrite.Deleted): Pair<List<Stored>, Boolean> {
        val index = rows.indexOfLast { stored ->
            stored.reading.source == write.source && stored.reading.externalId == write.externalId
        }
        return when {
            index == -1 -> rows to false
            isIgnored(rows[index], write.sourceRevision) -> rows to false
            else -> {
                val updated = rows[index].reading.copy(
                    sourceRevision = write.sourceRevision,
                    updatedAtMs = write.updatedAtMs,
                )
                val next = rows.toMutableList()
                next[index] = Stored(updated, deletedBy = DELETED_BY_SOURCE)
                next to true
            }
        }
    }

    private fun isIgnored(existing: Stored, incomingRevision: Long?): Boolean =
        existing.deletedBy == DELETED_BY_USER ||
            incomingRevision == null ||
            (existing.reading.sourceRevision != null && incomingRevision <= existing.reading.sourceRevision)

    private data class Stored(val reading: MealReading, val deletedBy: String? = null)

    private companion object {
        const val DELETED_BY_USER = "user"
        const val DELETED_BY_SOURCE = "source"
    }
}
