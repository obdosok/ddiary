package com.ddiary.ui.screen.chart

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

internal class ChartFakeMealRepository : MealRepository {
    private val meals = MutableStateFlow<List<MealReading>>(emptyList())
    var failure: Throwable? = null

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        error("Chart tests do not import meals")

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        failure?.let { failure -> flow { throw failure } }
            ?: meals.map { list ->
                list.filter { it.eventTime.utcEpochMs >= fromUtcEpochMs && it.eventTime.utcEpochMs < toUtcEpochMs }
                    .sortedWith(compareBy<MealReading> { it.eventTime.utcEpochMs }.thenBy { it.id })
            }

    fun emit(list: List<MealReading>) {
        meals.value = list
    }

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = flowOf(emptyList())
}
