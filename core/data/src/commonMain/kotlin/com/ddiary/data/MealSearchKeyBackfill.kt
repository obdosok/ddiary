package com.ddiary.data

import com.ddiary.data.db.LevelADatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * One-time batched backfill of `meal.search_key` and `meal_component.name_key` for rows written
 * before migration 13, computed in Kotlin so Unicode names fold correctly (D157). Runs on the
 * injected I/O dispatcher so composition roots keep it off the main thread (docs/specs/0003-core-data.md).
 */
internal open class MealSearchKeyBackfill(
    private val database: LevelADatabase,
    private val ioDispatcher: CoroutineDispatcher,
) {
    open suspend fun run(): Int = withContext(ioDispatcher) {
        val queries = database.mealQueries
        var updated = 0
        while (true) {
            val components = queries.selectComponentsMissingNameKey(limit = BATCH_SIZE).executeAsList()
            if (components.isEmpty()) break
            database.transaction {
                for (component in components) {
                    queries.updateComponentNameKey(
                        name_key = componentNameKey(component.name),
                        meal_id = component.meal_id,
                        component_order = component.component_order,
                    )
                }
            }
            updated += components.size
        }
        while (true) {
            val meals = queries.selectMealsMissingSearchKey(limit = BATCH_SIZE).executeAsList()
            if (meals.isEmpty()) break
            val namesByMealId = queries.selectComponentsByMealIdsChunked(meals.map { it.id })
                .groupBy({ it.meal_id }, { it.name })
            database.transaction {
                for (meal in meals) {
                    queries.updateMealSearchKey(
                        search_key = mealSearchKey(meal.text, namesByMealId[meal.id].orEmpty()),
                        id = meal.id,
                    )
                }
            }
            updated += meals.size
        }
        updated
    }

    private companion object {
        const val BATCH_SIZE = 500L
    }
}
