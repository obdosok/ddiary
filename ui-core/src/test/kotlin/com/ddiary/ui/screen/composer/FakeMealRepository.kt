package com.ddiary.ui.screen.composer

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.SourceId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow

internal class FakeMealRepository : MealRepository {
    val inserted = mutableListOf<MealReading>()
    val updated = mutableListOf<MealReading>()
    val softDeleted = mutableListOf<String>()
    var insertFailure: Throwable? = null
    var insertGate: CompletableDeferred<Unit>? = null
    var updateFailure: Throwable? = null
    var updateGate: CompletableDeferred<Unit>? = null
    var softDeleteFailure: Throwable? = null
    var softDeleteGate: CompletableDeferred<Unit>? = null
    var restoreFailure: Throwable? = null
    var searchFailure: Throwable? = null
    var findFailure: Throwable? = null
    var latestFailure: Throwable? = null
    val searchGates = mutableMapOf<String, CompletableDeferred<Unit>>()
    val searchedMeals = mutableListOf<String>()
    val searchedComponents = mutableListOf<String>()
    private val meals = MutableStateFlow<List<MealReading>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        MealImportWriteResult(written = 0, ignored = 0)

    override suspend fun insertManual(reading: MealReading) {
        insertGate?.await()
        insertFailure?.let { throw it }
        inserted += reading
        meals.value = meals.value + reading
    }

    override suspend fun findActiveById(id: String): MealReading? {
        findFailure?.let { throw it }
        return meals.value.lastOrNull { it.id == id && it.id !in deletedIds.value }
    }

    fun seed(reading: MealReading) {
        meals.value = meals.value + reading
    }

    override suspend fun update(reading: MealReading): Boolean {
        updateGate?.await()
        updateFailure?.let { throw it }
        if (reading.id in deletedIds.value || meals.value.none { it.id == reading.id }) return false
        updated += reading
        meals.value = meals.value.map { if (it.id == reading.id) reading else it }
        return true
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        softDeleteGate?.await()
        softDeleteFailure?.let { throw it }
        if (id in deletedIds.value || meals.value.none { it.id == id }) return false
        deletedIds.value = deletedIds.value + id
        softDeleted += id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        restoreFailure?.let { throw it }
        if (id !in deletedIds.value) return false
        deletedIds.value = deletedIds.value - id
        return true
    }

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        activeMeals { list ->
            list.filter { it.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs }
                .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> =
        activeMeals { list -> list.any { it.eventTime.utcEpochMs < utcEpochMs } }

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> =
        latestFailure?.let { failure -> flow { throw failure } } ?: activeMeals { list ->
            list.sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            ).take(limit.toInt())
        }

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> {
        searchedMeals += query
        searchGates[query]?.await()
        searchFailure?.let { throw it }
        val normalized = query.lowercase()
        return meals.value
            .filter { it.id !in deletedIds.value }
            .filter {
                (it.meal.components.isNotEmpty() || it.meal.reportedCarbsGrams != null ||
                    (it.meal.source == SourceId.MANUAL && it.meal.text.isNotBlank())) &&
                    searchKey(it).contains(normalized)
            }
            .sortedWith(
                compareByDescending<MealReading> { it.eventTime.utcEpochMs }.thenByDescending { it.id },
            )
            .take(limit)
    }

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> {
        searchedComponents += query
        searchGates[query]?.await()
        searchFailure?.let { throw it }
        val normalized = query.lowercase()
        return meals.value
            .filter { it.id !in deletedIds.value }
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
        val normalized = query.lowercase()
        return activeMeals { list ->
            list.filter { normalized.isEmpty() || searchKey(it).contains(normalized) }
                .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    private fun searchKey(reading: MealReading): String =
        (reading.meal.text + " " + reading.meal.components.joinToString(" ") { it.name })
            .trim()
            .lowercase()

    private fun <T> activeMeals(transform: (List<MealReading>) -> T): Flow<T> =
        combine(meals, deletedIds) { list, deleted ->
            transform(list.filterNot { it.id in deleted })
        }
}
