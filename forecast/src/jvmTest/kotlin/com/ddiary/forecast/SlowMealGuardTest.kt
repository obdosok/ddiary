package com.ddiary.forecast

import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealAbsorption
import com.ddiary.model.MealTimeline
import com.ddiary.model.TimedMeal
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guard of T08.36: no meal of the test-case and long-meal tables of spec 0011 Behavior 14 gets a narrower band under
 * version 3's slow rule than under version 2's (spec 0012 rules 6 and 10). Version 2's rule lives only here.
 */
class SlowMealGuardTest {
    private class Row(
        val name: String,
        val carbs: Double,
        val fat: Double,
        val protein: Double,
        val texture: MealTexture?,
        val sugarsShare: Double?,
    )

    private val rows = listOf(
        Row("dextrose 6 g", 6.0, 0.0, 0.0, MealTexture.SOLID, 1.0),
        Row("beer", 18.0, 0.0, 2.0, MealTexture.LIQUID, 0.3),
        Row("beer, texture unknown", 18.0, 0.0, 2.0, null, 0.3),
        Row("buckwheat 20 g", 20.0, 1.0, 4.0, MealTexture.SOLID, 0.02),
        Row("buckwheat 62 g", 62.0, 3.0, 12.0, MealTexture.SOLID, 0.02),
        Row("buckwheat with cutlets 767 kcal", 62.0, 39.0, 42.0, MealTexture.SOLID, 0.02),
        Row("pancakes with butter", 60.0, 20.0, 12.0, MealTexture.SOLID, 0.1),
        Row("ice cream", 22.0, 11.0, 4.0, MealTexture.SOLID, 0.9),
        Row("milk chocolate", 28.0, 15.0, 4.0, MealTexture.SOLID, 0.9),
        Row("[4] fast meal", 121.0, 5.0, 15.0, null, null),
        Row("[4] slower meal", 121.0, 22.0, 38.0, null, null),
        Row("pizza 300 g", 90.0, 30.0, 35.0, MealTexture.SOLID, 0.05),
        Row("pancakes with cheese and ham", 60.0, 30.0, 30.0, MealTexture.SOLID, 0.1),
        Row("spaghetti bolognese 350 g", 75.0, 20.0, 30.0, MealTexture.SOLID, 0.08),
    )

    private fun record(row: Row) = MealRecord(
        text = row.name,
        components = listOf(
            MealComponent(
                name = row.name,
                naturalUnit = NaturalUnit.PORTION,
                unitCount = 1.0,
                macrosPerUnit = Macronutrients(row.carbs, proteinGrams = row.protein, fatGrams = row.fat),
                texture = row.texture,
                sugarsShare = row.sugarsShare,
            ),
        ),
    )

    private fun slowUnderVersion2(timeMs: Long, meal: MealRecord): Boolean {
        val kcal = MealAbsorption.fatProteinKcal(meal)
        val parts = MealAbsorption.partsOf(timeMs, meal)
        val carbs = parts.sumOf { it.carbsGrams }
        val halfAt140 = carbs > 0.0 && CarbsOnBoard.at(timeMs + 140 * MINUTE_MS, parts) >= carbs / 2.0
        return kcal >= FORMER_SLOW_KCAL || halfAt140
    }

    private fun slowUnderVersion3(timeMs: Long, meal: MealRecord): Boolean {
        val timeline = MealTimeline.of(listOf(TimedMeal(timeMs, meal)), emptyList(), timeMs + 240 * MINUTE_MS)
        return timeline.timings.single().isSlow()
    }

    // The [4] fast meal was measured half absorbed at 100 min and version 3 gives 120, so version 2's carbs-on-board
    // arm ("still half at 140 min") no longer holds for it; the narrower band is the intended result.
    @Test
    fun onlyTheMeasuredFastMealGetsANarrowerBandThanUnderVersion2() {
        val narrower = rows.filter { row ->
            val meal = record(row)
            slowUnderVersion2(NOW_MS, meal) && !slowUnderVersion3(NOW_MS, meal)
        }
        assertEquals(listOf("[4] fast meal"), narrower.map { it.name })
    }
}
