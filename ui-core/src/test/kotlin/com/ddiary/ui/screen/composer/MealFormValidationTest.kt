package com.ddiary.ui.screen.composer

import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class MealFormValidationTest {
    @Test
    fun savingWithNoComponentsShowsNoComponentsErrorAndSendsNothing() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val idGenerator = com.ddiary.ui.screen.manualglucose.FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = mealRepository),
            idGenerator = idGenerator,
        )
        viewModel.onOpened()

        viewModel.mealForm.onSaveClicked()

        assertTrue(viewModel.state.value.meal.noComponentsError)
        assertTrue(mealRepository.inserted.isEmpty())
        assertTrue(idGenerator.issued.isEmpty())
        assertTrue(viewModel.state.value.isOpen)

        viewModel.mealForm.onComponentAdded("Oats")
        assertFalse(viewModel.state.value.meal.noComponentsError)
    }

    @Test
    fun blankNameShowsNameErrorAndExpandsTheFirstInvalidComponent() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        val first = viewModel.addSliceComponent(name = "Oats")
        val second = viewModel.addSliceComponent(name = "Toast")
        viewModel.mealForm.onComponentNameChanged(second, "   ")
        viewModel.mealForm.onComponentExpanded(first)

        viewModel.mealForm.onSaveClicked()

        val meal = viewModel.state.value.meal
        assertEquals(second, meal.expandedKey)
        assertEquals(MealValidationError.NameRequired, meal.errors[second]?.name)
        assertNull(meal.errors[first])
        assertTrue(mealRepository.inserted.isEmpty())
    }

    @Test
    fun everyComponentIsCheckedBeforeSavingAndTheFirstInvalidOneIsExpanded() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        val first = viewModel.addSliceComponent(name = "Oats")
        val second = viewModel.addSliceComponent(name = "Toast")
        viewModel.mealForm.onComponentNameChanged(first, " ")
        viewModel.mealForm.onComponentNameChanged(second, " ")
        viewModel.mealForm.onComponentCountChanged(second, "0")
        viewModel.mealForm.onComponentExpanded(second)

        viewModel.mealForm.onSaveClicked()

        val meal = viewModel.state.value.meal
        assertEquals(first, meal.expandedKey)
        assertEquals(MealValidationError.NameRequired, meal.errors[first]?.name)
        assertEquals(MealValidationError.NameRequired, meal.errors[second]?.name)
        assertEquals(MealValidationError.NotPositive, meal.errors[second]?.count)
        assertTrue(mealRepository.inserted.isEmpty())
    }

    @Test
    fun countMustBeANumberAndPositive() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCarbsChanged(key, "0.1")
        viewModel.mealForm.onComponentProteinChanged(key, "0.1")
        viewModel.mealForm.onComponentFatChanged(key, "0.1")

        viewModel.mealForm.onComponentCountChanged(key, "abc")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.count)

        viewModel.mealForm.onComponentCountChanged(key, "0")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotPositive, viewModel.state.value.meal.errors[key]?.count)

        viewModel.mealForm.onComponentCountChanged(key, "-2")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotPositive, viewModel.state.value.meal.errors[key]?.count)

        viewModel.mealForm.onComponentCountChanged(key, "Infinity")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.count)

        viewModel.mealForm.onComponentCountChanged(key, "NaN")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.count)
    }

    @Test
    fun macrosMustBeANumberNonNegativeAndNonFiniteRejected() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        viewModel.mealForm.onComponentCountChanged(key, "100")
        viewModel.mealForm.onComponentCarbsChanged(key, "abc")
        viewModel.mealForm.onComponentProteinChanged(key, "0.1")
        viewModel.mealForm.onComponentFatChanged(key, "0.1")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.carbs)

        viewModel.mealForm.onComponentCarbsChanged(key, "-1")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.Negative, viewModel.state.value.meal.errors[key]?.carbs)

        viewModel.mealForm.onComponentCarbsChanged(key, "0.1")
        viewModel.mealForm.onComponentProteinChanged(key, "")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.protein)

        viewModel.mealForm.onComponentProteinChanged(key, "Infinity")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.protein)

        viewModel.mealForm.onComponentProteinChanged(key, "0")
        viewModel.mealForm.onComponentFatChanged(key, "NaN")
        viewModel.mealForm.onSaveClicked()
        assertEquals(MealValidationError.NotANumber, viewModel.state.value.meal.errors[key]?.fat)

        viewModel.mealForm.onComponentFatChanged(key, "0")
        viewModel.mealForm.onSaveClicked()
        assertNull(viewModel.state.value.meal.errors[key])
    }

    @Test
    fun macrosMayNotWeighMoreThanGramsPerUnitOrOneGramForG() = runMealFormTest {
        val gramDraft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.G,
            countText = "100",
            carbsText = "0.5",
            proteinText = "0.4",
            fatText = "0.2",
        )
        val gramHarness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(gramDraft)))
        gramHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(
            MealValidationError.OverWeight(1.0),
            gramHarness.meal.errors[1]?.overWeight,
        )
        assertTrue(gramHarness.mealRepository.inserted.isEmpty())

        gramHarness.controller.onComponentFatChanged(1, "0.1")
        gramHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, gramHarness.mealRepository.inserted.size)

        val sliceDraft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.SLICE,
            countText = "2",
            carbsText = "20",
            proteinText = "10",
            fatText = "10",
            gramsPerUnit = 35.0,
        )
        val sliceHarness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(sliceDraft)))
        sliceHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(
            MealValidationError.OverWeight(35.0),
            sliceHarness.meal.errors[1]?.overWeight,
        )
        assertTrue(sliceHarness.mealRepository.inserted.isEmpty())

        sliceHarness.controller.onComponentCarbsChanged(1, "15")
        sliceHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, sliceHarness.mealRepository.inserted.size)
    }

    @Test
    fun aCountTimesAMacroThatOverflowsIsACountErrorAndIsNeverSaved() = runMealFormTest {
        val draft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.SLICE,
            countText = "100",
            carbsText = "1" + "0".repeat(307),
            proteinText = "0",
            fatText = "0",
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        harness.controller.onSaveClicked()
        advanceUntilIdle()

        assertEquals(MealValidationError.NotANumber, harness.meal.errors[1]?.count)
        assertTrue(harness.mealRepository.inserted.isEmpty())
        assertEquals(0.0, harness.meal.totalMacros.carbsGrams)
        assertNull(harness.meal.componentCarbs(1))
    }

    @Test
    fun editingAFieldClearsOnlyThatFieldsErrorAndMacroEditsClearTheWeightError() = runMealFormTest {
        val draft = mealDraft().copy(
            key = 1,
            nameText = " ",
            unit = NaturalUnit.G,
            countText = "abc",
            carbsText = "0.5",
            proteinText = "0.4",
            fatText = "0.2",
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))
        harness.controller.onSaveClicked()
        advanceUntilIdle()
        val errors = assertNotNull(harness.meal.errors[1])
        assertEquals(MealValidationError.NameRequired, errors.name)
        assertEquals(MealValidationError.NotANumber, errors.count)
        assertEquals(MealValidationError.OverWeight(1.0), errors.overWeight)

        harness.controller.onComponentNameChanged(1, "Oats")
        assertNull(harness.meal.errors[1]?.name)
        assertNotNull(harness.meal.errors[1]?.count)
        assertNotNull(harness.meal.errors[1]?.overWeight)

        harness.controller.onComponentCountChanged(1, "100")
        assertNull(harness.meal.errors[1]?.count)
        assertNotNull(harness.meal.errors[1]?.overWeight)

        harness.controller.onComponentFatChanged(1, "0.1")
        assertNull(harness.meal.errors[1]?.overWeight)
        assertNull(harness.meal.errors[1])
    }
}
