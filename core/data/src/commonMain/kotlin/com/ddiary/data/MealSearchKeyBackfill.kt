package com.ddiary.data

import com.ddiary.data.db.LevelADatabase

/**
 * One-time batched backfill of `meal.search_key` and `meal_component.name_key` for rows written
 * before migration 13, computed in Kotlin so Unicode names fold correctly (D157).
 */
internal class MealSearchKeyBackfill(private val database: LevelADatabase) {
    fun run(): Int {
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
            val namesByMealId = queries.selectComponentsByMealIds(meals.map { it.id })
                .executeAsList()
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
        return updated
    }

    private companion object {
        const val BATCH_SIZE = 500L
    }
}
