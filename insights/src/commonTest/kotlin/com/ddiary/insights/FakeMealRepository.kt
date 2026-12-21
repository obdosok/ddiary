package com.ddiary.insights

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal fun alertMeal(utcEpochMs: Long, carbsGrams: Double?): MealReading = MealReading(
    id = "meal$utcEpochMs",
    meal = MealRecord(text = "meal", components = emptyList(), reportedCarbsGrams = carbsGrams),
    eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
    externalId = null,
    updatedAtMs = 1_000L,
)

/** Serves the meals of the alert window only; the other port members are not used by the alert code. */
internal class FakeMealRepository : MealRepository {
    private val meals = MutableStateFlow<List<MealReading>>(emptyList())

    fun emit(list: List<MealReading>) {
        meals.value = list
    }

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        meals.map { list -> list.filter { it.eventTime.utcEpochMs in fromUtcEpochMs until toUtcEpochMs } }

    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult = unused()

    override suspend fun insertManual(reading: MealReading) = unused()

    override suspend fun findActiveById(id: String): MealReading? = unused()

    override suspend fun update(reading: MealReading): Boolean = unused()

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = unused()

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = unused()

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> = unused()

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> = unused()

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> = unused()

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = unused()

    override suspend fun restore(id: String): Boolean = unused()

    private fun unused(): Nothing = error("Not used by the alert code")
}
