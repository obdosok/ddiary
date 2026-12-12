package com.ddiary.domain

import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.Macronutrients
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DomainSmokeTest {

    @Test
    fun calculatesCaloriesDeterministicallyFromMacros() {
        val meal = Macronutrients(carbsGrams = 50.0, proteinGrams = 20.0, fatGrams = 10.0)
        assertEquals(370.0, meal.kcal)
    }

    @Test
    fun allowsZeroMacronutrients() {
        val empty = Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 0.0)
        assertEquals(0.0, empty.kcal)
    }

    @Test
    fun rejectsNegativeOrNonFiniteMacronutrients() {
        assertFailsWith<IllegalArgumentException> {
            Macronutrients(carbsGrams = -1.0, proteinGrams = 10.0, fatGrams = 5.0)
        }
        assertFailsWith<IllegalArgumentException> {
            Macronutrients(carbsGrams = 10.0, proteinGrams = -1.0, fatGrams = 5.0)
        }
        assertFailsWith<IllegalArgumentException> {
            Macronutrients(carbsGrams = 10.0, proteinGrams = 5.0, fatGrams = -1.0)
        }
        assertFailsWith<IllegalArgumentException> {
            Macronutrients(carbsGrams = Double.NaN, proteinGrams = 0.0, fatGrams = 0.0)
        }
        assertFailsWith<IllegalArgumentException> {
            Macronutrients(carbsGrams = 0.0, proteinGrams = Double.POSITIVE_INFINITY, fatGrams = 0.0)
        }
    }

    @Test
    fun convertsMgDlToMmolL() {
        val reading = GlucoseValue.fromMgDl(100.0)
        assertEquals(5.5, reading.mmolL)
    }

    @Test
    fun convertsMmolLToMgDl() {
        val reading = GlucoseValue.fromMmolL(5.5)
        assertEquals(99.1001, reading.mgDl)
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteGlucoseValues() {
        assertFailsWith<IllegalArgumentException> { GlucoseValue.fromMgDl(0.0) }
        assertFailsWith<IllegalArgumentException> { GlucoseValue.fromMmolL(-2.0) }
        assertFailsWith<IllegalArgumentException> { GlucoseValue.fromMgDl(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { GlucoseValue.fromMmolL(Double.POSITIVE_INFINITY) }
    }
}
