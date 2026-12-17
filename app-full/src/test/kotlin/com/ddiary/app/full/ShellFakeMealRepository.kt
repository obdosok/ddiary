package com.ddiary.app.full

import com.ddiary.diary.MealImportWrite
import com.ddiary.diary.MealImportWriteResult
import com.ddiary.diary.MealReading
import com.ddiary.diary.MealRepository
import com.ddiary.domain.meal.MealComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal class ShellFakeMealRepository : MealRepository {
    override suspend fun importBatch(writes: List<MealImportWrite>): MealImportWriteResult =
        MealImportWriteResult(written = 0, ignored = 0)

    override suspend fun insertManual(reading: MealReading) = Unit

    override suspend fun findActiveById(id: String): MealReading? = null

    override suspend fun update(reading: MealReading): Boolean = false

    override suspend fun softDelete(id: String, deletedAtMs: Long): Boolean = false

    override suspend fun restore(id: String): Boolean = false

    override fun observeMealsBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<MealReading>> =
        flowOf(emptyList())

    override fun observeHasMealsBefore(utcEpochMs: Long): Flow<Boolean> = flowOf(false)

    override fun observeLatestMeals(limit: Long): Flow<List<MealReading>> = flowOf(emptyList())

    override suspend fun searchMeals(query: String, limit: Int): List<MealReading> = emptyList()

    override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> = emptyList()

    override fun observeMealsMatching(query: String): Flow<List<MealReading>> = flowOf(emptyList())
}
