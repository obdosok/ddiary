package com.ddiary.ui.screen.chart

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.SourceId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

internal class ChartFakeMealRepository : MealRepository {
    private val meals = MutableStateFlow<List<MealReading>>(emptyList())
    private val deletedIds = MutableStateFlow<Set<String>>(emptySet())
    var failure: Throwable? = null

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        error("Chart tests do not import meals")

    override suspend fun insertManual(reading: MealReading) {
        meals.value = meals.value + reading
    }

    override suspend fun findActiveById(id: String): MealReading? =
        meals.value.lastOrNull { it.id == id && it.id !in deletedIds.value }

    override suspend fun update(reading: MealReading): Boolean {
        if (reading.id in deletedIds.value || meals.value.none { it.id == reading.id }) return false
        meals.value = meals.value.map { if (it.id == reading.id) reading else it }
        return true
    }

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean {
        if (id in deletedIds.value || meals.value.none { it.id == id }) return false
        deletedIds.value = deletedIds.value + id
        return true
    }

    override suspend fun restore(id: String): Boolean {
        if (id !in deletedIds.value) return false
        deletedIds.value = deletedIds.value - id
        return true
    }

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        failure?.let { failure -> flow { throw failure } }
            ?: combine(meals, deletedIds) { list, deleted ->
                list.filter {
                    it.id !in deleted &&
                        it.eventTime.utcEpochMs >= fromUtcEpochMs &&
                        it.eventTime.utcEpochMs < toUtcEpochMs
                }.sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

    fun emit(list: List<MealReading>) {
        meals.value = list
        deletedIds.value = emptySet()
    }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = flowOf(emptyList())

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> {
        failure?.let { throw it }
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
        failure?.let { throw it }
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
        return combine(meals, deletedIds) { list, deleted ->
            list.filter { meal ->
                meal.id !in deleted &&
                    (normalized.isEmpty() || searchKey(meal).contains(normalized))
            }.sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
        }
    }

    private fun searchKey(reading: MealReading): String =
        (reading.meal.text + " " + reading.meal.components.joinToString(" ") { it.name })
            .trim()
            .lowercase()
}
