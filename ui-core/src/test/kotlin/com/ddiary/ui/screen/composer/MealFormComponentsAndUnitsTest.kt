package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormComponentsAndUnitsTest {
    @Test
    fun addingAComponentCreatesAnExpandedGramRowWithEmptyMacrosAndManualSource() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()

        viewModel.mealForm.onComponentAdded("Oats")

        val state = viewModel.state.value
        val key = assertNotNull(state.meal.expandedKey)
        val draft = state.meal.components.single()
        assertEquals(key, draft.key)
        assertEquals("Oats", draft.nameText)
        assertEquals("100", draft.countText)
        assertEquals(100.0, draft.countExact)
        assertEquals(NaturalUnit.G, draft.unit)
        assertEquals("", draft.carbsText)
        assertEquals("", draft.proteinText)
        assertEquals("", draft.fatText)
        assertNull(draft.carbsExact)
        assertNull(draft.proteinExact)
        assertNull(draft.fatExact)
        assertNull(draft.gramsPerUnit)
        assertNull(draft.texture)
        assertFalse(draft.isDish)
        assertEquals(MacroSource.MANUAL, draft.macroSource)
        assertFalse(state.meal.noComponentsError)
    }

    @Test
    fun blankComponentNameIsIgnored() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()

        viewModel.mealForm.onComponentAdded("   ")

        assertTrue(viewModel.state.value.meal.components.isEmpty())
        assertNull(viewModel.state.value.meal.expandedKey)
    }

    @Test
    fun onlyOneRowExpandsAtATimeAndCanCollapse() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val firstKey = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentAdded("Toast")
        val secondKey = requireNotNull(viewModel.state.value.meal.expandedKey)
        assertNotEquals(firstKey, secondKey)

        viewModel.mealForm.onComponentExpanded(firstKey)
        assertEquals(firstKey, viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCollapsed()
        assertNull(viewModel.state.value.meal.expandedKey)
    }

    @Test
    fun removingAComponentRemovesItsErrorsAndExpansion() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentNameChanged(key, " ")
        viewModel.mealForm.onSaveClicked()
        assertNotNull(viewModel.state.value.meal.errors[key])

        viewModel.mealForm.onComponentRemoved(key)

        val meal = viewModel.state.value.meal
        assertTrue(meal.components.isEmpty())
        assertTrue(meal.errors.isEmpty())
        assertNull(meal.expandedKey)
        assertNull(meal.unitDialogFor)
    }

    @Test
    fun countStepsUseTenForGramsAndMlAndHalfForACountedUnit() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCountIncremented(key)
        assertEquals("110", viewModel.state.value.meal.components.single().countText)
        viewModel.mealForm.onComponentCountDecremented(key)
        assertEquals("100", viewModel.state.value.meal.components.single().countText)

        viewModel.mealForm.onUnitSelected(key, "ml")
        viewModel.mealForm.onComponentCountDecremented(key)
        assertEquals("90", viewModel.state.value.meal.components.single().countText)

        viewModel.mealForm.onUnitSelected(key, "slice")
        viewModel.mealForm.onComponentCountChanged(key, "1,5")
        viewModel.mealForm.onComponentCountIncremented(key)
        assertEquals("2", viewModel.state.value.meal.components.single().countText)
        assertEquals(2.0, viewModel.state.value.meal.components.single().countExact)
    }

    @Test
    fun countStepsNeverGoToZeroOrBelow() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCountChanged(key, "5")
        viewModel.mealForm.onComponentCountDecremented(key)
        assertEquals("5", viewModel.state.value.meal.components.single().countText)

        viewModel.mealForm.onUnitSelected(key, "slice")
        viewModel.mealForm.onComponentCountChanged(key, "0,5")
        viewModel.mealForm.onComponentCountDecremented(key)
        assertEquals("0,5", viewModel.state.value.meal.components.single().countText)
        assertTrue(viewModel.state.value.meal.components.single().countValue()!! > 0.0)
    }

    @Test
    fun commaAndPointAreAcceptedWithoutRounding() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        val key = viewModel.addSliceComponent(name = "Oats", count = "")
        viewModel.mealForm.onComponentCountChanged(key, "1,5")
        viewModel.mealForm.onComponentCarbsChanged(key, "2,345")
        viewModel.mealForm.onComponentProteinChanged(key, "0")
        viewModel.mealForm.onComponentFatChanged(key, "0")
        assertEquals(3.5175, requireNotNull(viewModel.state.value.meal.componentCarbs(key)), 1e-12)

        viewModel.mealForm.onComponentCountChanged(key, "1.5")
        viewModel.mealForm.onComponentCarbsChanged(key, "2.345")
        assertEquals(3.5175, requireNotNull(viewModel.state.value.meal.componentCarbs(key)), 1e-12)
    }

    @Test
    fun selectingATypedUnitTrimsItAndRejectsBlank() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Nuts")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)

        viewModel.mealForm.onUnitDialogOpened(key)
        assertEquals(key, viewModel.state.value.meal.unitDialogFor)
        viewModel.mealForm.onUnitSelected(key, "   ")
        assertEquals(key, viewModel.state.value.meal.unitDialogFor)
        assertEquals(NaturalUnit.G, viewModel.state.value.meal.components.single().unit)

        viewModel.mealForm.onUnitSelected(key, "  handful ")
        assertNull(viewModel.state.value.meal.unitDialogFor)
        assertEquals("handful", viewModel.state.value.meal.components.single().unit.code)
        assertFalse(viewModel.state.value.meal.components.single().unit.isBuiltIn)

        viewModel.mealForm.onUnitDialogOpened(key)
        viewModel.mealForm.onUnitSelected(key, " SLICE ")
        assertEquals(NaturalUnit.SLICE, viewModel.state.value.meal.components.single().unit)
        assertNull(viewModel.state.value.meal.unitDialogFor)
    }

    @Test
    fun switchingBetweenGramsAndACountedUnitConvertsThroughKnownGramsAndBack() = runMealFormTest {
        val draft = mealDraft().copy(
            unit = NaturalUnit.SLICE,
            countText = "2",
            countExact = 2.0,
            carbsText = "20",
            proteinText = "4",
            fatText = "2",
            gramsPerUnit = 35.0,
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        harness.controller.onUnitSelected(1, "g")

        val grams = harness.meal.components.single()
        assertEquals(NaturalUnit.G, grams.unit)
        assertEquals("70", grams.countText)
        assertEquals(70.0, grams.countExact)
        assertEquals("0.6", grams.carbsText)
        assertEquals(20.0 / 35.0, requireNotNull(grams.carbsExact), 1e-12)
        assertEquals(4.0 / 35.0, requireNotNull(grams.proteinExact), 1e-12)
        assertEquals(2.0 / 35.0, requireNotNull(grams.fatExact), 1e-12)
        assertEquals(35.0, grams.gramsPerUnit)

        harness.controller.onUnitSelected(1, "slice")

        val slices = harness.meal.components.single()
        assertEquals(NaturalUnit.SLICE, slices.unit)
        assertEquals("2", slices.countText)
        assertEquals(2.0, slices.countExact)
        assertEquals("20", slices.carbsText)
        assertEquals(20.0, requireNotNull(slices.carbsExact), 1e-12)
        assertEquals(4.0, requireNotNull(slices.proteinExact), 1e-12)
        assertEquals(2.0, requireNotNull(slices.fatExact), 1e-12)
        assertEquals(35.0, slices.gramsPerUnit)
    }

    @Test
    fun switchingWithTinyGramsOrOverflowingConversionKeepsValuesAndClearsGrams() = runMealFormTest {
        val tinyGramsDraft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.G,
            countText = "1",
            countExact = 1.0,
            carbsText = "1",
            proteinText = "0",
            fatText = "0",
            gramsPerUnit = 1e-320,
        )
        val tinyHarness = createMealHarness(
            scope = this,
            meal = MealFormUiState(components = listOf(tinyGramsDraft)),
        )

        tinyHarness.controller.onUnitSelected(1, "slice")

        val slice = tinyHarness.meal.components.single()
        assertEquals(NaturalUnit.SLICE, slice.unit)
        assertEquals("1", slice.countText)
        assertEquals("1", slice.carbsText)
        assertNull(slice.gramsPerUnit)

        val overflowDraft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.SLICE,
            countText = "1",
            countExact = 1e308,
            carbsText = "1",
            carbsExact = 1.0,
            proteinText = "0",
            proteinExact = 0.0,
            fatText = "0",
            fatExact = 0.0,
            gramsPerUnit = 10.0,
        )
        val overflowHarness = createMealHarness(
            scope = this,
            meal = MealFormUiState(components = listOf(overflowDraft)),
        )

        overflowHarness.controller.onUnitSelected(1, "g")

        val grams = overflowHarness.meal.components.single()
        assertEquals(NaturalUnit.G, grams.unit)
        assertEquals("1", grams.countText)
        assertEquals("1", grams.carbsText)
        assertNull(grams.gramsPerUnit)
    }

    @Test
    fun switchingBetweenGramsAndCountedWithoutKnownGramsKeepsValuesAndClearsGrams() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCountChanged(key, "50")
        viewModel.mealForm.onComponentBasisChanged(key, false)
        viewModel.mealForm.onComponentCarbsChanged(key, "0.2")
        viewModel.mealForm.onComponentProteinChanged(key, "0.1")
        viewModel.mealForm.onComponentFatChanged(key, "0")

        viewModel.mealForm.onUnitSelected(key, "slice")

        val sliced = viewModel.state.value.meal.components.single()
        assertEquals(NaturalUnit.SLICE, sliced.unit)
        assertEquals("50", sliced.countText)
        assertEquals("0.2", sliced.carbsText)
        assertNull(sliced.gramsPerUnit)

        viewModel.mealForm.onUnitSelected(key, "g")
        val grams = viewModel.state.value.meal.components.single()
        assertEquals(NaturalUnit.G, grams.unit)
        assertEquals("50", grams.countText)
        assertEquals("0.2", grams.carbsText)
        assertNull(grams.gramsPerUnit)
    }

    @Test
    fun switchingBetweenTwoCountedUnitsKeepsValuesAndClearsGrams() = runMealFormTest {
        val draft = mealDraft().copy(
            unit = NaturalUnit.SLICE,
            countText = "2",
            countExact = 2.0,
            carbsText = "20",
            proteinText = "4",
            fatText = "2",
            gramsPerUnit = 35.0,
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        harness.controller.onUnitSelected(1, "piece")

        val piece = harness.meal.components.single()
        assertEquals(NaturalUnit.PIECE, piece.unit)
        assertEquals("2", piece.countText)
        assertEquals("20", piece.carbsText)
        assertNull(piece.gramsPerUnit)
    }

    @Test
    fun aTypedUserUnitReachesTheSavedComponent() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Nuts")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onUnitSelected(key, "  handful ")
        viewModel.mealForm.onComponentCountChanged(key, "1")
        viewModel.mealForm.onComponentCarbsChanged(key, "5")
        viewModel.mealForm.onComponentProteinChanged(key, "2")
        viewModel.mealForm.onComponentFatChanged(key, "1")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val saved = mealRepository.inserted.single().meal.components.single()
        assertEquals(NaturalUnit.fromCode("handful"), saved.naturalUnit)
        assertEquals("handful", saved.naturalUnit.code)
        assertEquals(1.0, saved.unitCount)
        assertEquals(5.0, saved.macrosPerUnit.carbsGrams)
        assertEquals(2.0, saved.macrosPerUnit.proteinGrams)
        assertEquals(1.0, saved.macrosPerUnit.fatGrams)
        assertEquals(MacroSource.MANUAL, saved.macroSource)
    }
}
