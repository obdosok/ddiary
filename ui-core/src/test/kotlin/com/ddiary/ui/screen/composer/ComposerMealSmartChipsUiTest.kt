package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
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
    fun theIdleFormShowsOneRepeatListWithAReasonUnderEachName() {
        newForm(pastMeal("Porridge"), pastMeal("Porridge", day = 13), pastMeal("Toast", hour = 2))

        composeRule.onNodeWithText("REPEAT").assertIsDisplayed()
        composeRule.onNodeWithText("Porridge").assertIsDisplayed()
        composeRule.onNodeWithText("usually at this time · 2 times this month").assertIsDisplayed()
        composeRule.onNodeWithText("Toast").assertIsDisplayed()
        composeRule.onNodeWithText("today, 02:00").assertIsDisplayed()
        composeRule.onAllNodesWithText("30 g").assertCountEquals(2)
        composeRule.onAllNodesWithText("RECENT · REPEAT").assertCountEquals(0)
        composeRule.onAllNodesWithText("USUALLY AT THIS TIME").assertCountEquals(0)
    }

    @Test
    fun aFavouriteRowHasAStarAndTheFavouriteReason() {
        val fakes = InsulinFakes()
        fakes.meal.seed(pastMeal("Porridge"))
        fakes.favourites.seed(Favourite(FavouriteKind.MEAL, "Bread", listOf(oats()), pinnedAtMs = 1))
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("★ Bread").assertIsDisplayed()
        composeRule.onNodeWithText("favourite").assertIsDisplayed()
    }

    @Test
    fun typingReplacesTheListWithResultsAndClearingRestoresIt() {
        val viewModel = newForm(pastMeal("Porridge"), pastMeal("Porridge", day = 13))

        viewModel.mealForm.onSearchFocusChanged(true)
        viewModel.mealForm.onSearchChanged("zzz")
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("usually at this time", substring = true).assertCountEquals(0)

        viewModel.mealForm.onSearchClosed()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("usually at this time · 2 times this month").assertIsDisplayed()
    }

    @Test
    fun aRowOnAnEmptyFormFillsItAndKeepsTheTime() {
        val viewModel = newForm(pastMeal("Porridge"))
        val time = viewModel.state.value.time.selected

        composeRule.onNodeWithText("Porridge").performClick()
        composeRule.waitForIdle()

        val meal = viewModel.state.value.meal
        assertEquals("Porridge", meal.description)
        assertEquals(listOf("Oats"), meal.components.map { it.nameText })
        assertEquals(time, viewModel.state.value.time.selected)
    }

    @Test
    fun aRowOnAFormWithComponentsAppendsAndTheListShowsAtMostThreeRows() {
        val viewModel = newForm(*(1..5).map { pastMeal("Meal $it", hour = 11 - it) }.toTypedArray())
        viewModel.mealForm.onComponentAdded("Rice")
        viewModel.mealForm.onComponentCollapsed()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Meal 3").assertIsDisplayed()
        composeRule.onAllNodesWithText("Meal 4").assertCountEquals(0)
        composeRule.onNodeWithText("Meal 1").performClick()
        composeRule.waitForIdle()

        val meal = viewModel.state.value.meal
        assertEquals(listOf("Rice", "Oats"), meal.components.map { it.nameText })
        assertEquals("", meal.description)
    }

    private fun newForm(vararg meals: MealReading): ComposerViewModel {
        val fakes = InsulinFakes()
        meals.forEach(fakes.meal::seed)
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.showComposerSheet(viewModel)
        return viewModel
    }

    /** A meal at [hour] o'clock on the fake clock's day: 11:00 is inside the chip window, 02:00 is not. */
    private fun pastMeal(text: String, hour: Int = 11, day: Int = 14): MealReading = storedMeal(
        text = text,
        time = EventTime(epochMs(2026, 12, day, hour, 0), utcOffsetSeconds = 0),
        components = listOf(oats()),
        portionFactor = 1.0,
    ).copy(id = "meal-$text-$day-$hour")

    private fun oats() = MealComponent(
        name = "Oats",
        naturalUnit = NaturalUnit.SLICE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        gramsPerUnit = 35.0,
    )
}
