package com.ddiary.ui.screen.chart

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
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
}
