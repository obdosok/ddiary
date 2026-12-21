package com.ddiary.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MealCarbsTest {
    @Test
    fun acceptsZeroCarbsAndNullTau() {
        val meal = MealCarbs(timeMs = 0L, carbsGrams = 0.0)
        assertEquals(0.0, meal.carbsGrams)
        assertNull(meal.absorptionTauMinutes)
    }

    @Test
    fun rejectsNegativeOrNonFiniteCarbs() {
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, -0.1) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, Double.NaN) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, Double.POSITIVE_INFINITY) }
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteTau() {
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, absorptionTauMinutes = 0.0) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, absorptionTauMinutes = -40.0) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, absorptionTauMinutes = Double.NaN) }
        val infinite = Double.POSITIVE_INFINITY
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, absorptionTauMinutes = infinite) }
    }

    @Test
    fun acceptsSmallPositiveTau() {
        assertEquals(1e-6, MealCarbs(0L, 50.0, absorptionTauMinutes = 1e-6).absorptionTauMinutes)
    }

    @Test
    fun theLagDefaultsToZeroAndMustBeFiniteAndNotNegative() {
        assertEquals(0.0, MealCarbs(0L, 50.0).lagMinutes)
        assertEquals(30.0, MealCarbs(0L, 50.0, lagMinutes = 30.0).lagMinutes)
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, lagMinutes = -0.1) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, lagMinutes = Double.NaN) }
        assertFailsWith<IllegalArgumentException> { MealCarbs(0L, 50.0, lagMinutes = Double.POSITIVE_INFINITY) }
    }
}
