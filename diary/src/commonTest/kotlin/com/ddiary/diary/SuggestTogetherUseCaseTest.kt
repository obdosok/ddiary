package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SuggestTogetherUseCaseTest {
    private val meals = FakeMealRepository()
    private val useCase = SuggestTogetherUseCase(meals)

    @Test
    fun namesInTheSameManualMealCountOncePerMealAndNeedTwoMeals() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", at(1), "Beer", "Chips"),
                manual("b", at(2), "Beer", "Chips", "Nuts"),
                manual("c", at(3), "Beer", "Nuts"),
            ),
        )

        val rows = useCase.observe(listOf("Beer")).first()

        assertEquals(listOf("Nuts", "Chips"), rows.map { it.name })
        assertEquals(listOf(2, 2), rows.map { it.count })
    }

    @Test
    fun aSingleCoOccurrenceIsBelowTheThreshold() = runTest {
        meals.emitMeals(listOf(manual("a", at(1), "Beer", "Chips"), manual("b", at(2), "Beer")))

        assertTrue(useCase.observe(listOf("Beer")).first().isEmpty())
    }

    @Test
    fun mealsWithinThirtyMinutesFormOneBasketAndFarMealsDoNot() = runTest {
        meals.emitMeals(
            listOf(
                manual("a1", at(1), "Beer"),
                manual("a2", at(1) + 20 * MINUTE, "Chips"),
                manual("b1", at(2), "Beer"),
                manual("b2", at(2) + 30 * MINUTE, "Chips"),
                manual("c1", at(3), "Beer"),
                manual("c2", at(3) + 31 * MINUTE, "Chips"),
            ),
        )

        val rows = useCase.observe(listOf("beer")).first()

        assertEquals(listOf("Chips" to 2), rows.map { it.name to it.count })
    }

    @Test
    fun aTitleOnlyMealCountsAsOneNameWithItsReportedCarbs() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", at(1), "Beer"),
                imported("a2", at(1) + 10 * MINUTE, "Pizza slice", 30.0),
                manual("b", at(2), "Beer"),
                imported("b2", at(2) + 5 * MINUTE, "pizza slice", 40.0),
                titleOnly("t", at(3), "Beer"),
            ),
        )

        val row = useCase.observe(listOf("Beer")).first().single()

        assertEquals("pizza slice", row.name)
        assertEquals(40.0, row.component.carbsGramsPerUnit)
        assertEquals(NaturalUnit.PORTION, row.component.naturalUnit)
    }

    @Test
    fun namesAreComparedByThePartBeforeTheFirstBracketOrComma() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", at(1), "Bread", "Butter, salted"),
                manual("b", at(2), "bread (rye)", "Butter (unsalted)"),
            ),
        )

        val rows = useCase.observe(listOf("Bread (white), slice")).first()

        assertEquals(listOf("Butter (unsalted)" to 2), rows.map { it.name to it.count })
    }

    @Test
    fun aNameThatStartsWithABracketIsComparedWhole() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", at(1), "(homemade) jam", "Toast"),
                manual("b", at(2), "(homemade) jam", "Toast"),
                manual("c", at(3), "(shop) jam", "Cheese"),
                manual("d", at(4), "(shop) jam", "Cheese"),
            ),
        )

        val rows = useCase.observe(listOf("(homemade) jam")).first()

        assertEquals(listOf("Toast"), rows.map { it.name })
    }

    @Test
    fun addedNamesAreExcludedAndMatchedByNameKey() = runTest {
        meals.emitMeals(
            listOf(manual("a", at(1), "Beer", "Chips", "Nuts"), manual("b", at(2), "Beer", "Chips", "Nuts")),
        )

        val rows = useCase.observe(listOf(" BEER ", "chips")).first()

        assertEquals(listOf("Nuts"), rows.map { it.name })
    }

    @Test
    fun rankByCountThenNewestAndAtMostThree() = runTest {
        meals.emitMeals(
            listOf(
                manual("a", at(1), "Beer", "A", "B", "C", "D"),
                manual("b", at(2), "Beer", "A", "B", "C", "D"),
                manual("c", at(3), "Beer", "A", "C"),
                manual("d", at(4), "Beer", "A", "D"),
            ),
        )

        val rows = useCase.observe(listOf("Beer")).first()

        assertEquals(listOf("A", "D", "C"), rows.map { it.name })
        assertEquals(listOf(4, 3, 3), rows.map { it.count })
    }

    @Test
    fun theCandidateCarriesItsNewestAmountAndNothingIsSuggestedForNoAddedNames() = runTest {
        meals.emitMeals(listOf(manual("a", at(1), "Beer", "Chips"), manual("b", at(2), "Beer", "Chips")))

        assertEquals(100.0, useCase.observe(listOf("Beer")).first().single().component.unitCount)
        assertTrue(useCase.observe(emptyList()).first().isEmpty())
    }

    @Test
    fun theCandidateTakesItsMealsFactorInTheAmountAndTheSameFoodStaysOneRow() = runTest {
        meals.emitMeals(listOf(sweets("a", at(1), count = 2.0, factor = 1.0), sweets("b", at(2), 1.0, 2.0)))

        val row = useCase.observe(listOf("Tea")).first().single()

        assertEquals("Sweet" to 2, row.name to row.count)
        assertEquals(2.0, row.component.unitCount)
    }

    private fun sweets(id: String, at: Long, count: Double, factor: Double) = manual(id, at, "Tea").let {
        val sweet = component("Sweet").copy(unitCount = count)
        it.copy(meal = it.meal.copy(components = it.meal.components + sweet, portionFactor = factor))
    }

    private fun at(n: Int) = n * DAY

    private fun manual(id: String, at: Long, vararg names: String) = MealReading(
        id = id,
        meal = MealRecord(text = "", components = names.map { component(it) }),
        eventTime = EventTime(at, 0),
        externalId = null,
        updatedAtMs = at,
    )

    private fun titleOnly(id: String, at: Long, text: String) = MealReading(
        id = id,
        meal = MealRecord(text = text, components = emptyList()),
        eventTime = EventTime(at, 0),
        externalId = null,
        updatedAtMs = at,
    )

    private fun imported(id: String, at: Long, text: String, carbs: Double?) = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = carbs,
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
        macrosPerUnit = Macronutrients(carbsGrams = 0.01, proteinGrams = 0.0, fatGrams = 0.0),
    )

    private companion object {
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
    }
}
