package com.ddiary.forecast

import com.ddiary.domain.meal.MealTexture
import com.ddiary.model.CarbsOnBoard
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Spec 0012 rules 6 and 10: slow = half absorbed at 140 min or later, OR the former SLOW rule. Synthetic meals. */
class SlowMealTest {
    private val engine = BaselineForecastEngine()
    private val mealTime = NOW_MS - 60 * MINUTE_MS

    private fun width(meal: ForecastMeal?): Double {
        val point = engine.forecast(baselineContext(meals = listOfNotNull(meal))).points[12]
        return point.highMgDl - point.lowMgDl
    }

    private fun halfAbsorbedBy140(meal: ForecastMeal) =
        CarbsOnBoard.at(meal.timeMs + 140 * MINUTE_MS, meal.parts) < meal.carbsGrams / 2

    private val ownerCases: Map<String, ForecastMeal> = mapOf(
        "dextrose" to componentMeal(mealTime, listOf(mealPart(20.0, MealTexture.LIQUID, 1.0))),
        "beer" to componentMeal(mealTime, listOf(mealPart(20.0, MealTexture.LIQUID, 0.05))),
        "beer with nuts" to componentMeal(
            mealTime,
            listOf(mealPart(20.0, MealTexture.LIQUID, 0.05), mealPart(6.0, MealTexture.SOLID, null, 265.0)),
        ),
        "pancakes" to componentMeal(mealTime, listOf(mealPart(60.0, MealTexture.SOFT, null, 170.0))),
        "pancakes with butter" to componentMeal(
            mealTime,
            listOf(mealPart(60.0, MealTexture.SOFT, null, 170.0), mealPart(0.0, MealTexture.SOLID, null, 72.0)),
        ),
        "buckwheat with cutlets" to componentMeal(
            mealTime,
            listOf(mealPart(40.0, MealTexture.SOFT, 0.0, 40.0), mealPart(0.0, MealTexture.SOLID, null, 305.0)),
        ),
        "date" to componentMeal(mealTime, listOf(mealPart(18.0, MealTexture.SOFT, 0.95, 10.0))),
        "ice cream" to componentMeal(mealTime, listOf(mealPart(24.0, MealTexture.LIQUID, 0.85, 113.0))),
    )

    @Test
    fun noOwnerCaseGetsANarrowerBandThanUnderTheFormerRule() {
        val base = width(null)
        for ((name, meal) in ownerCases) {
            val former = if (meal.fatProteinKcal >= FORMER_SLOW_KCAL) base * 1.25 else base
            assertTrue(width(meal) >= former - 1e-9, "$name: ${width(meal)} narrower than former $former")
        }
        assertEquals(base * 1.25, width(ownerCases.getValue("buckwheat with cutlets")), 1e-9)
        assertEquals(base, width(ownerCases.getValue("beer")), 1e-9)
    }

    @Test
    fun theFormerRuleStillWidensAMealHalfAbsorbedBefore140Minutes() {
        val meal = componentMeal(mealTime, listOf(mealPart(20.0, MealTexture.LIQUID, 1.0, 250.0)))
        assertTrue(halfAbsorbedBy140(meal))
        assertTrue(meal.isSlow())
        assertEquals(width(null) * 1.25, width(meal), 1e-9)
    }

    @Test
    fun aMealHalfAbsorbedAt140MinutesOrLaterWidensWithLittleFatProtein() {
        val meal = componentMeal(mealTime, listOf(mealPart(40.0, MealTexture.SOLID, 0.0, 150.0)))
        assertTrue(meal.fatProteinKcal < FORMER_SLOW_KCAL)
        assertFalse(halfAbsorbedBy140(meal))
        assertTrue(meal.isSlow())
        assertEquals(width(null) * 1.25, width(meal), 1e-9)
    }

    @Test
    fun aFastMealWithoutFatProteinDoesNotWiden() {
        val meal = totalsMeal(mealTime, 40.0)
        assertFalse(meal.isSlow())
        assertEquals(width(null), width(meal), 1e-9)
    }

    @Test
    fun theBacktestSlowGroupUsesTheSamePredicate() {
        val halfLate = componentMeal(mealTime, listOf(mealPart(40.0, MealTexture.SOLID, 0.0, 150.0)))
        val fatFast = componentMeal(mealTime, listOf(mealPart(20.0, MealTexture.LIQUID, 1.0, 250.0)))
        val fast = totalsMeal(mealTime, 40.0)
        val actual = mapOf(30 to 100.0)
        val cases = listOf(halfLate, fatFast, fast).map { backtestCase(actual = actual, meals = listOf(it)) }
        val report = ForecastBacktest.run(ConstantEngine(100.0), cases)
        assertEquals(2, report.stats(BacktestGroup.SLOW, 30)!!.engine.n)
        assertEquals(1, report.stats(BacktestGroup.FAST, 30)!!.engine.n)
    }
}
