package com.ddiary.diary

import kotlin.test.Test
import kotlin.test.assertEquals

class MealTextTest {
    @Test
    fun typedNameWinsAndBlankNameJoinsComponentNames() {
        assertEquals("Lunch", mealTextOrAuto("Lunch", listOf("Rice", "Egg")))
        assertEquals("Rice, Egg", mealTextOrAuto("  ", listOf("Rice", "Egg")))
        assertEquals("", mealTextOrAuto("", emptyList()))
    }
}
