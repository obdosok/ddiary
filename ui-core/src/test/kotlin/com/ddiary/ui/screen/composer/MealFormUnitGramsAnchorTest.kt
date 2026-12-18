package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.TestScope

class MealFormUnitGramsAnchorTest {
    private fun TestScope.harness(draft: MealComponentDraft) =
        createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

    private fun beer(grams: Double? = null) = MealComponentDraft(
        key = 1,
        nameText = "Beer",
        countText = "1",
        unit = NaturalUnit.PORTION,
        carbsText = "18",
        carbsExact = 18.0,
        proteinText = "2",
        proteinExact = 2.0,
        fatText = "0",
        fatExact = 0.0,
        gramsPerUnit = grams,
        gramsText = grams?.let { "100" }.orEmpty(),
    ).anchoredNow()

    private fun MealControllerHarness.macros() = meal.components.single().let {
        Triple(it.carbsValue(), it.proteinValue(), it.fatValue())
    }

    @Test
    fun typingGramsWithBlankGramsAtTheAnchorKeepsTheMacros() = runMealFormTest {
        val h = harness(beer())

        listOf("1", "10", "100").forEach { h.controller.onComponentGramsChanged(1, it) }

        assertEquals(Triple(18.0, 2.0, 0.0), h.macros())
        assertEquals(100.0, h.meal.components.single().gramsPerUnit)
    }

    @Test
    fun typingGramsFromKnownGramsEndsAtTheExactRatio() = runMealFormTest {
        val h = harness(beer(grams = 100.0))

        listOf("2", "20", "200").forEach { h.controller.onComponentGramsChanged(1, it) }

        assertEquals(Triple(36.0, 4.0, 0.0), h.macros())
    }

    @Test
    fun clearingTheGramsRestoresTheAnchorMacros() = runMealFormTest {
        val h = harness(beer(grams = 100.0))
        h.controller.onComponentGramsChanged(1, "200")

        h.controller.onComponentGramsChanged(1, "")

        assertEquals(Triple(18.0, 2.0, 0.0), h.macros())
        assertNull(h.meal.components.single().gramsPerUnit)
    }

    @Test
    fun editingAMacroThenChangingGramsScalesFromTheNewValue() = runMealFormTest {
        val h = harness(beer(grams = 100.0))

        h.controller.onComponentCarbsChanged(1, "10")
        h.controller.onComponentGramsChanged(1, "5")
        h.controller.onComponentGramsChanged(1, "50")

        assertEquals(Triple(5.0, 1.0, 0.0), h.macros())
    }

    @Test
    fun aSizeChipStillScalesFromTheAnchor() = runMealFormTest {
        val h = harness(beer(grams = 100.0).copy(largeGrams = 250.0))

        h.controller.onComponentSizeSelected(1, MealSize.LARGE)

        assertEquals(Triple(45.0, 5.0, 0.0), h.macros())
    }
}
