package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertCountEquals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealSummaryUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()

    private fun viewModel(): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(meal = meals)).apply { onOpened() }

    private fun typeInField(text: String) {
        val field = hasSetTextAction() and (hasText("Find or describe a dish") or hasText("Add more"))
        composeRule.onNode(field).performScrollTo().performClick()
        composeRule.onNode(field).performTextInput(text)
        composeRule.waitForIdle()
    }

    @Test
    fun theSummaryShowsThePinnedTotalAndTheAddedRows() {
        val vm = viewModel()
        vm.addSliceComponent(name = "Oats", count = "2", carbs = "10", protein = "3", fat = "1")
        vm.addSliceComponent(name = "Milk", count = "1", carbs = "5", protein = "3", fat = "1")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)

        composeRule.onNodeWithText("25 g carbs").assertIsDisplayed()
        composeRule.onNodeWithText("ADDED").assertIsDisplayed()
        composeRule.onNodeWithText("Oats").assertIsDisplayed()
        composeRule.onNodeWithText("Milk").assertIsDisplayed()
        composeRule.onNodeWithText("Add more").assertIsDisplayed()
    }

    @Test
    fun theCrossRemovesTheRowAndATapOnTheRowOpensTheSheet() {
        val vm = viewModel()
        vm.addSliceComponent(name = "Oats")
        val milk = vm.addSliceComponent(name = "Milk")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)

        composeRule.onNodeWithText("Milk").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(milk, vm.state.value.meal.expandedKey)
        composeRule.runOnIdle { vm.mealForm.onComponentCollapsed() }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Remove Oats").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("Milk"), vm.state.value.meal.components.map { it.nameText })
    }

    @Test
    fun saveWithoutParsingSavesATitleOnlyMealWithUnknownCarbs() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        typeInField("beet soup")

        composeRule.onNodeWithText("Save without parsing").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) { meals.inserted.isNotEmpty() }
        composeRule.waitForIdle()

        val saved = meals.inserted.single().meal
        assertEquals("beet soup", saved.text)
        assertTrue(saved.components.isEmpty())
        assertNull(saved.carbsGrams)
        assertTrue(!vm.state.value.isOpen)
    }

    @Test
    fun saveWithoutParsingIsHiddenOnceTheFormHasAComponent() {
        val vm = viewModel()
        vm.addSliceComponent(name = "Oats")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)
        typeInField("beet soup")

        composeRule.onNodeWithText("New food \"beet soup\"").assertIsDisplayed()
        composeRule.onAllNodesWithText("Save without parsing").assertCountEquals(0)
    }

    @Test
    fun aTitleOnlyMealOpensWithItsTitleInTheFieldAndNoSummary() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        composeRule.runOnIdle { vm.openMeal(storedMeal(text = "beet soup", components = emptyList()), meals) }
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction() and hasText("beet soup")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Edit the meal name").assertExists()
        composeRule.onAllNodesWithText("Carbs not set").assertCountEquals(0)
    }

    @Test
    fun aTitleOnlyMealInTheEditorHasNoFavouriteChipAndSaveWithoutParsingWritesTheRetypedTitle() {
        val vm = viewModel()
        val stored = storedMeal(text = "beet soup", components = emptyList())
        meals.seed(stored)
        composeRule.showComposerSheet(vm)
        composeRule.runOnIdle { vm.openMeal(stored, meals) }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("☆ Add the whole meal to favourites").assertCountEquals(0)
        composeRule.onAllNodesWithText("★ Meal in favourites").assertCountEquals(0)

        composeRule.onNode(hasSetTextAction() and hasText("beet soup")).performTextReplacement("beet soup with bread")
        composeRule.waitForIdle()
        // A retyped field is a search: the footer is gone and the result row saves the field text (T10.86).
        composeRule.onNodeWithText("Save without parsing").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) { meals.updated.isNotEmpty() }
        composeRule.waitForIdle()

        assertEquals("beet soup with bread", meals.updated.single().meal.text)
        assertTrue(meals.updated.single().meal.components.isEmpty())
    }

    @Test
    fun aSearchResultOfATitleOnlyMealShowsCarbsUnknownAndATapFillsTheField() {
        val vm = viewModel()
        meals.seed(storedMeal(text = "beet soup", components = emptyList()))
        composeRule.showComposerSheet(vm)
        typeInField("beet")
        composeRule.waitUntil(5_000L) { composeRule.onAllNodesWithText("carbs unknown")
            .fetchSemanticsNodes().isNotEmpty() }

        composeRule.onNodeWithText("carbs unknown").performClick()
        composeRule.waitForIdle()

        assertEquals("beet soup", vm.state.value.meal.search.query)
        assertTrue(vm.state.value.meal.components.isEmpty())
        composeRule.onNodeWithText("Save without parsing").assertIsDisplayed()
    }
}
