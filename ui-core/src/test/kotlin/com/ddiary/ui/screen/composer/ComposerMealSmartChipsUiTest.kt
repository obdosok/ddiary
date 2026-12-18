package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealSmartChipsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theIdleFormShowsTheTimeOfDayChipsAndTheRecentRows() {
        newForm(pastMeal("Porridge"), pastMeal("Toast", hour = 2))

        composeRule.onNodeWithText("USUALLY AT THIS TIME").assertIsDisplayed()
        composeRule.onNodeWithText("Porridge · 30 g").assertIsDisplayed()
        composeRule.onNodeWithText("RECENT · REPEAT").assertIsDisplayed()
        composeRule.onNodeWithText("today, 02:00").assertIsDisplayed()
        composeRule.onAllNodesWithText("today, 11:00").assertCountEquals(0)
    }

    @Test
    fun aChipOnAnEmptyFormFillsItAndKeepsTheTime() {
        val viewModel = newForm(pastMeal("Porridge"))
        val time = viewModel.state.value.time.selected

        composeRule.onNodeWithText("Porridge · 30 g").performClick()
        composeRule.waitForIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Porridge", meal.description)
        assertEquals(listOf("Oats"), meal.components.map { it.nameText })
        assertEquals(time, viewModel.state.value.time.selected)
    }

    @Test
    fun aChipOnAFormWithComponentsAppendsAndTheRecentRowsGo() {
        val viewModel = newForm(pastMeal("Porridge"))
        viewModel.mealForm.onComponentAdded("Rice")
        viewModel.mealForm.onComponentCollapsed()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("RECENT · REPEAT").assertCountEquals(0)
        composeRule.onNodeWithText("Porridge · 30 g").performClick()
        composeRule.waitForIdle()

        val meal = viewModel.state.value.meal
        assertEquals(listOf("Rice", "Oats"), meal.components.map { it.nameText })
        assertEquals("", meal.description)
        composeRule.onNodeWithText("Porridge · 30 g").assertIsDisplayed()
    }

    @Test
    fun aRecentRowRepeatsTheMeal() {
        val viewModel = newForm(pastMeal("Porridge"), pastMeal("Toast", hour = 2))

        composeRule.onNodeWithText("today, 02:00").performClick()
        composeRule.waitForIdle()

        assertEquals("Toast", viewModel.state.value.meal.description)
        composeRule.onAllNodesWithText("RECENT · REPEAT").assertCountEquals(0)
    }

    private fun newForm(vararg meals: MealReading): ComposerViewModel {
        val fakes = InsulinFakes()
        meals.forEach(fakes.meal::seed)
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.showComposerSheet(viewModel)
        return viewModel
    }

    /** A meal at [hour] o'clock on the fake clock's day: 11:00 is inside the chip window, 02:00 is not. */
    private fun pastMeal(text: String, hour: Int = 11): MealReading = storedMeal(
        text = text,
        time = EventTime(epochMs(2026, 12, 14, hour, 0), utcOffsetSeconds = 0),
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
    )
}
