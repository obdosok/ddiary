package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ObserveRecentMealsUseCaseTest {
    private val meals = FakeMealRepository()
    private val useCase = ObserveRecentMealsUseCase(meals)

    @Test
    fun duplicateMealsCollapseKeepingTheNewestAndOrderIsNewestFirst() = runTest {
        meals.emitMeals(
            listOf(
                manual("a1", "Oats", 1_000),
                manual("b", "Soup", 2_000),
                manual("a2", "  OATS ", 3_000),
            ),
        )

        assertEquals(listOf("a2", "b"), useCase.observe().first().map { it.id })
    }

    @Test
    fun sameTextWithDifferentComponentNamesStaysDistinct() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", "Lunch", 1_000, "Rice"),
                manual("b", "Lunch", 2_000, "Pasta"),
            ),
        )

        assertEquals(listOf("b", "a"), useCase.observe().first().map { it.id })
    }

    @Test
    fun atMostFourMealsAreReturned() = runTest {
        meals.emitMeals((1..7).map { manual("m$it", "Meal $it", it * 1_000L) })

        assertEquals(listOf("m7", "m6", "m5", "m4"), useCase.observe().first().map { it.id })
    }

    @Test
    fun repeatsOfOneMealDoNotCrowdOutOlderDistinctMeals() = runTest {
        meals.emitMeals(
            (1..30).map { manual("r$it", "Oats", 100_000L + it) } +
                listOf(
                    manual("old1", "Soup", 3_000),
                    manual("old2", "Rice", 2_000),
                    manual("old3", "Eggs", 1_000),
                ),
        )

        assertEquals(listOf("r30", "old1", "old2", "old3"), useCase.observe().first().map { it.id })
    }

    @Test
    fun importedAndManualMealsMixAndAMealWithoutAnyNameIsLeftOut() = runTest {
        meals.emitMeals(
            listOf(
                manual("manual", "Oats", 1_000),
                imported("imported", "Pasta", 2_000),
                imported("nameless", "", 3_000),
            ),
        )

        assertEquals(listOf("imported", "manual"), useCase.observe().first().map { it.id })
    }

    @Test
    fun chipNameIsTheTextElseTheComponentNames() {
        assertEquals("Oats", manual("a", " Oats ", 1).chipName())
        val unnamed = MealReading(
            id = "u",
            meal = MealRecord(text = "", components = listOf(component("Rice"), component("Beans"))),
            eventTime = EventTime(1, 0),
            externalId = null,
            updatedAtMs = 1,
        )
        assertEquals("Rice, Beans", unnamed.chipName())
    }

    private fun manual(id: String, text: String, at: Long, componentName: String = "Item"): MealReading =
        MealReading(
            id = id,
            meal = MealRecord(text = text, components = listOf(component(componentName))),
            eventTime = EventTime(at, 0),
            externalId = null,
            updatedAtMs = at,
        )

    private fun imported(id: String, text: String, at: Long): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = 20.0,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(at, 0),
        externalId = "ext-$id",
        updatedAtMs = at,
    )

    private fun component(name: String) = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.G,
        unitCount = 100.0,
        macrosPerUnit = Macronutrients(carbsGrams = 0.1, proteinGrams = 0.0, fatGrams = 0.0),
    )
}
