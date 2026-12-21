package com.ddiary.model

import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The rows of spec 0011 Behavior 12 with their exact inputs; each half-absorbed time within 2 min. */
class MealAbsorptionTest {
    private val withinTable = 2.0

    private fun assertHalf(expected: Double, meal: MealRecord) {
        val actual = halfAbsorbedMinutes(meal)
        assertEquals(expected, actual, withinTable, "half absorbed at $actual min, table $expected")
    }

    private fun totalsOnly(carbs: Double, fatProteinKcal: Double) = MealRecord(
        text = "meal",
        components = emptyList(),
        reportedCarbsGrams = carbs,
        reportedProteinGrams = 0.0,
        reportedFatGrams = fatProteinKcal / 9.0,
    )

    @Test
    fun hasTheVersionOfTheSpec() {
        assertEquals(ModelVersion("meal-absorption", 2), MealAbsorption.version)
    }

    @Test
    fun dextroseTablet() = assertHalf(28.0, mealOf(part(20.0, MealTexture.LIQUID, 1.0)))

    @Test
    fun beer() = assertHalf(68.0, mealOf(part(20.0, MealTexture.LIQUID, 0.05)))

    @Test
    fun date() = assertHalf(57.0, mealOf(part(18.0, MealTexture.SOFT, 0.95, fatProteinKcal = 10.0)))

    @Test
    fun cookedBuckwheatCarbsOnly() = assertHalf(94.0, mealOf(part(40.0, MealTexture.SOFT, 0.0)))

    @Test
    fun cookedBuckwheatWithItsOwnProtein() =
        assertHalf(115.0, mealOf(part(40.0, MealTexture.SOFT, 0.0, fatProteinKcal = 40.0)))

    @Test
    fun solidStarchWithoutFat() = assertHalf(106.0, mealOf(part(40.0, MealTexture.SOLID, 0.0)))

    @Test
    fun buckwheatWithCutletsIsTheWholeMealsFatProtein() {
        val buckwheat = part(40.0, MealTexture.SOFT, 0.0, fatProteinKcal = 40.0)
        val cutlets = part(0.0, MealTexture.SOLID, null, fatProteinKcal = 305.0)
        val meal = mealOf(buckwheat, cutlets)
        assertEquals(1, partsOf(meal).size, "a component without carbs gives no part")
        assertHalf(174.0, meal)
        assertTrue(halfAbsorbedMinutes(meal) >= 140.0)
    }

    @Test
    fun unknownTextureFollowsTheFormerClassesAtBothOfTheirPoints() {
        assertHalf(101.0, totalsOnly(40.0, 0.0))
        assertHalf(176.0, totalsOnly(40.0, 200.0))
        assertHalf(196.0, totalsOnly(40.0, 345.0))
        assertHalf(101.0, mealOf(part(40.0, null, 0.9)))
        assertHalf(176.0, mealOf(part(40.0, null, null, fatProteinKcal = 200.0)))
        assertHalf(196.0, mealOf(part(40.0, null, 0.3, fatProteinKcal = 345.0)))
    }

    @Test
    fun ceilingsAtSaturation() {
        val saturated = 1e9
        assertHalf(220.0, mealOf(part(40.0, MealTexture.SOFT, 0.0, fatProteinKcal = saturated)))
        assertHalf(220.0, mealOf(part(40.0, MealTexture.SOLID, 0.0, fatProteinKcal = saturated)))
        assertHalf(250.0, totalsOnly(40.0, saturated))
    }

    @Test
    fun aDateIsFasterThanCookedBuckwheatThoughBothAreSoftWithoutFat() {
        val date = halfAbsorbedMinutes(mealOf(part(18.0, MealTexture.SOFT, 0.95, fatProteinKcal = 10.0)))
        val buckwheat = halfAbsorbedMinutes(mealOf(part(40.0, MealTexture.SOFT, 0.0)))
        assertTrue(date < buckwheat, "date $date, buckwheat $buckwheat")
    }
}
