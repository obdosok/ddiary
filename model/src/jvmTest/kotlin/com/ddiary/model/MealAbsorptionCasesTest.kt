package com.ddiary.model

import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import kotlin.math.exp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fallbacks and the owner's cases of T08.29; all inputs are synthetic and illustrative. */
class MealAbsorptionCasesTest {
    private val minute = 60_000L

    private fun formerFastOnBoard(carbs: Double, timeMs: Long): Double {
        val minutes = (timeMs - ABSORPTION_MEAL_MS) / 60_000.0
        if (minutes <= 0.0) return carbs
        val x = minutes / 60.0
        return carbs * (1.0 + x) * exp(-x)
    }

    private fun shift(fatProteinKcal: Double) = 1.0 + 1.5 * fatProteinKcal / (fatProteinKcal + 200.0)

    @Test
    fun aMealWithNoTextureSugarsOrFatProteinIsExactlyTheFormerFastCurve() {
        val totals = MealRecord(text = "meal", components = emptyList(), reportedCarbsGrams = 50.0)
        val component = mealOf(part(50.0, null, null))
        for (meal in listOf(totals, component)) {
            val parts = partsOf(meal)
            assertEquals(listOf(MealCarbs(ABSORPTION_MEAL_MS, 50.0, 60.0, 0.0)), parts)
            for (minutes in listOf(-5L, 0L, 1L, 30L, 60L, 101L, 180L, 360L)) {
                val at = ABSORPTION_MEAL_MS + minutes * minute
                assertEquals(formerFastOnBoard(50.0, at), CarbsOnBoard.at(at, parts), "at $minutes min")
            }
        }
    }

    @Test
    fun noTextureAndNoSugarsShareUsesOnlyTheMacroShiftWithoutLag() {
        val parts = partsOf(mealOf(part(30.0, null, null, fatProteinKcal = 120.0)))
        assertEquals(listOf(MealCarbs(ABSORPTION_MEAL_MS, 30.0, 60.0 * shift(120.0), 0.0)), parts)
    }

    @Test
    fun anUnknownSugarsShareWithAKnownTextureIsNoFreeSugarSpeedUp() {
        assertEquals(
            partsOf(mealOf(part(30.0, MealTexture.SOFT, 0.0))),
            partsOf(mealOf(part(30.0, MealTexture.SOFT, null))),
        )
    }

    @Test
    fun aMealWithoutCarbsHasNoParts() {
        assertTrue(partsOf(mealOf(part(0.0, MealTexture.SOLID, 0.2, fatProteinKcal = 300.0))).isEmpty())
        assertTrue(partsOf(MealRecord(text = "meal", components = emptyList(), reportedFatGrams = 9.0)).isEmpty())
    }

    @Test
    fun thePortionFactorScalesTheCarbsAndTheFatProtein() {
        val single = mealOf(part(20.0, MealTexture.SOLID, 0.0, fatProteinKcal = 100.0))
        val doubled = single.copy(portionFactor = 2.0)
        val expected = mealOf(part(40.0, MealTexture.SOLID, 0.0, fatProteinKcal = 200.0))
        assertEquals(partsOf(expected), partsOf(doubled))
        assertEquals(200.0, MealAbsorption.fatProteinKcal(doubled), 1e-9)
    }

    @Test
    fun beerWithNutsIsTwoPartsAndTheNutsFatShiftsBoth() {
        val beer = part(20.0, MealTexture.LIQUID, 0.05)
        val nuts = part(6.0, MealTexture.SOLID, null, fatProteinKcal = 265.0)
        val alone = partsOf(mealOf(beer)).single()
        val parts = partsOf(mealOf(beer, nuts))
        assertEquals(2, parts.size)
        assertEquals(alone.absorptionTauMinutes!! * shift(265.0), parts[0].absorptionTauMinutes!!, 1e-9)
        assertEquals(3.0, parts[0].lagMinutes)
        assertEquals((20.0 + 25.0) * shift(265.0), parts[1].absorptionTauMinutes!!, 1e-9)
        assertEquals(30.0, parts[1].lagMinutes)
        assertTrue(halfAbsorbedMinutes(listOf(parts[0])) > halfAbsorbedMinutes(listOf(alone)))
    }

    @Test
    fun aSpoonOfButterMovesPancakesByAboutElevenMinutesWithoutAJump() {
        fun pancakes(butterFatGrams: Double) = mealOf(
            part(60.0, MealTexture.SOFT, null, fatProteinKcal = 170.0),
            part(0.0, MealTexture.SOLID, null, fatProteinKcal = butterFatGrams * 9.0),
        )
        val shiftMinutes = halfAbsorbedMinutes(pancakes(8.0)) - halfAbsorbedMinutes(pancakes(0.0))
        assertEquals(11.0, shiftMinutes, 2.0, "butter moved the pancakes by $shiftMinutes min")
        var previous = halfAbsorbedMinutes(pancakes(0.0))
        for (step in 1..16) {
            val current = halfAbsorbedMinutes(pancakes(step * 0.5))
            assertTrue(current > previous && current - previous < 1.5, "step $step: $previous -> $current")
            previous = current
        }
    }

    @Test
    fun iceCreamStartsEarlyWithALongerTailThanDextrose() {
        val iceCream = partsOf(mealOf(part(24.0, MealTexture.LIQUID, 0.85, fatProteinKcal = 113.0)))
        val dextrose = partsOf(mealOf(part(24.0, MealTexture.LIQUID, 1.0)))
        assertEquals(3.0, iceCream.single().lagMinutes)
        assertTrue(CarbsOnBoard.appearanceRate(ABSORPTION_MEAL_MS + 5 * minute, iceCream) > 0.0)
        for (minutes in listOf(60L, 90L, 120L)) {
            val at = ABSORPTION_MEAL_MS + minutes * minute
            assertTrue(CarbsOnBoard.at(at, iceCream) > CarbsOnBoard.at(at, dextrose), "at $minutes min")
        }
        assertTrue(halfAbsorbedMinutes(iceCream) > halfAbsorbedMinutes(dextrose))
    }
}
