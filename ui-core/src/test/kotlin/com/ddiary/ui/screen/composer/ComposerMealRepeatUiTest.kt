package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealRepeatUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val mealName = hasText("Porridge") and hasContentDescription("Edit the meal name")

    @Test
    fun repeatRowsShowNameAndCarbsAndATapFillsTheForm() {
        val viewModel = newForm(recentMeal("Porridge"))

        composeRule.onNodeWithText("REPEAT").assertIsDisplayed()
        composeRule.onNodeWithText("Porridge").assertIsDisplayed()
        composeRule.onNodeWithText("30 g").assertIsDisplayed()
        composeRule.onNodeWithText("Porridge").performClick()
        composeRule.waitForIdle()

        composeRule.onNode(mealName).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Oats", substring = true).assertIsDisplayed()
        assertEquals(1, viewModel.state.value.meal.components.size)
    }

    @Test
    fun theRowIsAbsentWithoutMeals() {
        newForm()

        composeRule.onNodeWithText("REPEAT").assertDoesNotExist()
    }

    @Test
    fun theRowIsAbsentInTheEditor() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        fakes.meal.seed(recentMeal("Other", id = "other"))
        viewModel.openMeal(recentMeal("Porridge"), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("REPEAT").assertDoesNotExist()
        composeRule.onNodeWithText("Repeat").assertIsDisplayed()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun theRowStaysReachableAtOnePointFiveFontScale() {
        newForm(recentMeal("Two cheese sandwiches with tomato and mayonnaise"))

        composeRule.onNodeWithText("REPEAT").assertIsDisplayed()
        composeRule.onNodeWithText("Two cheese sandwiches with tomato and mayonnaise").assertIsDisplayed()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun theEditorActionsStayDisplayedAtOnePointFiveFontScale() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(recentMeal("Porridge"), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Repeat").assertIsDisplayed()
    }

    @Test
    fun repeatFromTheEditorOpensANewForm() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(recentMeal("Porridge"), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Repeat").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        assertNull(viewModel.state.value.editingRecordId)
    }

    @Test
    fun repeatFromTheImportedViewOpensANewFormWithEmptyUnreportedMacros() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(importedMeal(carbs = 41.0, protein = null, fat = null), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Repeat").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete").assertDoesNotExist()
        // The name row, the portion row and its automatic name.
        composeRule.onAllNodesWithText("Beet soup").assertCountEquals(3)
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        assertEquals("", viewModel.state.value.meal.components.single().proteinText)
    }

    private fun newForm(vararg meals: MealReading): ComposerViewModel {
        val fakes = InsulinFakes()
        meals.forEach(fakes.meal::seed)
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.showComposerSheet(viewModel)
        return viewModel
    }

    private fun recentMeal(text: String, id: String = STORED_MEAL_ID): MealReading =
        storedMeal(
            text = text,
            time = EventTime(epochMs(2026, 12, 14, 2, 0), utcOffsetSeconds = 0),
            components = listOf(
                MealComponent(
                    name = "Oats",
                    naturalUnit = NaturalUnit.SLICE,
                    unitCount = 2.0,
                    macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
                    gramsPerUnit = 35.0,
                ),
            ),
            portionFactor = 1.0,
        ).copy(id = id)
}
