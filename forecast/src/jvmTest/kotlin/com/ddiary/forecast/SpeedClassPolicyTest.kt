package com.ddiary.forecast

import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealCarbs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SpeedClassPolicyTest {
    @Test
    fun classesCarryTheirTau() {
        assertEquals(60.0, MealSpeedClass.FAST.absorptionTauMinutes)
        assertEquals(105.0, MealSpeedClass.SLOW.absorptionTauMinutes)
        assertEquals("speed-class-v1", SpeedClassPolicy.VERSION_ID)
    }

    @Test
    fun thresholdIsTwoFatProteinUnits() {
        // 9 * 19.9 + 4 * 5 = 199.1 kcal = 1.991 units; 9 * 20 + 4 * 5 = 200 kcal = 2.0 units
        assertEquals(MealSpeedClass.FAST, SpeedClassPolicy.classify(fatGrams = 19.9, proteinGrams = 5.0))
        assertEquals(MealSpeedClass.SLOW, SpeedClassPolicy.classify(fatGrams = 20.0, proteinGrams = 5.0))
        assertEquals(MealSpeedClass.SLOW, SpeedClassPolicy.classify(fatGrams = 0.0, proteinGrams = 50.0))
        assertEquals(MealSpeedClass.FAST, SpeedClassPolicy.classify(fatGrams = 0.0, proteinGrams = 0.0))
    }

    @Test
    fun missingMacroCountsAsZero() {
        assertEquals(MealSpeedClass.FAST, SpeedClassPolicy.classify(null, null))
        assertEquals(MealSpeedClass.SLOW, SpeedClassPolicy.classify(fatGrams = 80.0, proteinGrams = null))
        assertEquals(MealSpeedClass.SLOW, SpeedClassPolicy.classify(fatGrams = null, proteinGrams = 80.0))
        assertEquals(MealSpeedClass.FAST, SpeedClassPolicy.classify(fatGrams = 10.0, proteinGrams = null))
    }

    @Test
    fun rejectsNegativeAndNonFiniteInputs() {
        listOf(-0.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach { bad ->
            assertFailsWith<IllegalArgumentException> { SpeedClassPolicy.classify(bad, 1.0) }
            assertFailsWith<IllegalArgumentException> { SpeedClassPolicy.classify(1.0, bad) }
            assertFailsWith<IllegalArgumentException> { SpeedClassPolicy.classify(bad, null) }
            assertFailsWith<IllegalArgumentException> { SpeedClassPolicy.classify(null, bad) }
        }
    }

    @Test
    fun halfAbsorbedTimeMatchesTheClass() {
        assertHalfAbsorbedNear(MealSpeedClass.FAST, expectedMinutes = 100)
        assertHalfAbsorbedNear(MealSpeedClass.SLOW, expectedMinutes = 175)
    }

    private fun assertHalfAbsorbedNear(speedClass: MealSpeedClass, expectedMinutes: Int) {
        val carbs = 50.0
        val meal = MealCarbs(timeMs = 0L, carbsGrams = carbs, absorptionTauMinutes = speedClass.absorptionTauMinutes)
        val halfMinute = (1..400).first { CarbsOnBoard.at(it * 60_000L, listOf(meal)) <= carbs / 2 }
        assertTrue(
            kotlin.math.abs(halfMinute - expectedMinutes) <= 3,
            "$speedClass half-absorbed at $halfMinute min, expected about $expectedMinutes",
        )
    }
}
