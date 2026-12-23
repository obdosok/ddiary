package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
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
import com.ddiary.domain.meal.MacroSource
import com.ddiary.ui.screen.manualglucose.FakeLogger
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
class ComposerMealInlineSearchUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()
    private val library = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))

    private fun viewModel(logger: FakeLogger = FakeLogger()): ComposerViewModel =
        createComposerViewModel(
            insulin = InsulinFakes(meal = meals, foodDefaults = library),
            logger = logger,
        ).apply { onOpened() }

    private fun entryField() = hasSetTextAction() and (hasText(ENTRY) or hasText(ENTRY_MORE))

    private fun openSearch() {
        composeRule.openMealSearch()
    }

    private fun typeQuery(text: String) {
        composeRule.onNode(entryField()).performTextInput(text)
        composeRule.waitForIdle()
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun theFieldReplacesTheDescriptionFieldAndFocusShowsTheResultsInline() {
        composeRule.showComposerSheet(viewModel())

        composeRule.onNodeWithText(ENTRY).assertIsDisplayed()
        composeRule.onAllNodesWithText("For example: 2 cheese sandwiches").assertCountEquals(0)
        composeRule.onAllNodesWithText("+ Component").assertCountEquals(0)

        openSearch()

        composeRule.onNode(hasSetTextAction() and hasText(ENTRY)).assertIsDisplayed()
        composeRule.onAllNodesWithText("Meal details").assertCountEquals(0)
    }

    @Test
    fun typingShowsTheResultsAndHidesTheRepeatListAndTheRestOfTheForm() {
        meals.seed(pastMeal(atMs = epochMs(2026, 12, 14, 11, 0)))
        composeRule.showComposerSheet(viewModel())
        composeRule.onNodeWithText("REPEAT").assertIsDisplayed()

        openSearch()
        typeQuery("porr")
        awaitText("Past meals · repeat")

        composeRule.onAllNodesWithText("REPEAT").assertCountEquals(0)
        composeRule.onAllNodesWithText("Meal details").assertCountEquals(0)
    }

    @Test
    fun aPickIntoAFormWithAHandSetFactorKeepsThatFactorAndTheCardShowsIt() {
        meals.seed(pastMeal(portionFactor = 2.0))
        val vm = viewModel()
        vm.addSliceComponent()
        vm.mealForm.onComponentCollapsed()
        vm.mealForm.onPortionFactorChanged(2.0)
        composeRule.showComposerSheet(vm)

        openSearch()
        typeQuery("porr")
        awaitText("Past meals · repeat")
        composeRule.onNodeWithText("Porridge with oats").performClick()
        composeRule.waitForIdle()

        val meal = vm.state.value.meal
        assertEquals(1.0 / 3.0 * 2.0, meal.components.last().countExact)
        assertEquals(2.0, meal.portionFactor)
        composeRule.onNodeWithText("×2 to the whole meal").assertIsDisplayed()
    }

    @Test
    fun clearReturnsToTheFormWithoutChanges() {
        meals.seed(pastMeal())
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("porr")
        awaitText("Past meals · repeat")

        composeRule.onNodeWithContentDescription("Clear").performClick()
        composeRule.waitForIdle()

        assertEquals(emptyList(), vm.state.value.meal.components)
        assertEquals("", vm.state.value.meal.description)
        composeRule.onAllNodesWithText("Meal details").assertCountEquals(0)
        composeRule.onNodeWithText(ENTRY).assertIsDisplayed()
    }

    @Test
    fun anEmptyQueryShowsTheNewestMealsAndFoods() {
        meals.seed(pastMeal())
        composeRule.showComposerSheet(viewModel())

        openSearch()
        awaitText("Past meals · repeat")

        composeRule.onNodeWithText("Past meals · repeat").assertIsDisplayed()
        composeRule.onNodeWithText("Foods · add to meal").assertIsDisplayed()
        composeRule.onNodeWithText("Porridge with oats").assertIsDisplayed()
        composeRule.onAllNodesWithText("New food", substring = true).assertCountEquals(0)
    }

    @Test
    fun aMealPickOnAnEmptyFormFillsIt() {
        meals.seed(pastMeal(text = "Porridge with oats", portionFactor = 2.0))
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("porr")
        awaitText("C 0 g")

        composeRule.onNode(hasText("Porridge with oats") and hasText("C 0 g")).performClick()
        composeRule.waitForIdle()

        val meal = vm.state.value.meal
        assertEquals("Porridge with oats", meal.description)
        assertEquals(1.0, meal.portionFactor)
        assertEquals(listOf("Oats"), meal.components.map { it.nameText })
        assertEquals(2.0 / 3.0, meal.components.single().countExact)
        composeRule.onAllNodesWithText("Past meals", substring = true, ignoreCase = true).assertCountEquals(0)
        composeRule.onNodeWithText("Meal details").assertIsDisplayed()
    }

    @Test
    fun aMealPickOnAFormWithComponentsAppendsAndKeepsTheFormValues() {
        meals.seed(pastMeal(text = "Porridge with oats", portionFactor = 2.0))
        val vm = viewModel()
        vm.mealForm.onComponentAdded("Rice")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("porr")
        awaitText("Porridge with oats")

        composeRule.onNodeWithText("Porridge with oats").performClick()
        composeRule.waitForIdle()

        val meal = vm.state.value.meal
        assertEquals(listOf("Rice", "Oats"), meal.components.map { it.nameText })
        assertEquals(1.0, meal.portionFactor)
        assertEquals("", meal.description)
    }

    @Test
    fun aFoodPickAddsTheComponentAndOpensItsSheet() {
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("oat")
        awaitText("Component from history · 1 slice (35 g): C 12.3 · P 3.3 · F 1.5")

        composeRule.onNodeWithText("Component from history", substring = true).performClick()
        composeRule.waitForIdle()

        val meal = vm.state.value.meal
        assertEquals(listOf("Oats"), meal.components.map { it.nameText })
        assertEquals(meal.components.single().key, meal.expandedKey)
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun aLibraryFoodPickIsMarkedLibraryAndHistoryComesFirst() {
        val riceCakes = historyOats().copy(name = "Rice cakes")
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(riceCakes))) })
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("ric")
        awaitText("Food library")

        composeRule.onNode(hasText("Rice") and hasText("Food library", substring = true)).performClick()
        composeRule.waitForIdle()

        val draft = vm.state.value.meal.components.single()
        assertEquals("Rice", draft.nameText)
        assertEquals(MacroSource.LIBRARY, draft.macroSource)
        composeRule.onNodeWithText("library").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theNewFoodRowAddsAComponentNamedWithTheQuery() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        typeQuery("Kefir")
        awaitText("New food \"Kefir\"")

        composeRule.onNodeWithText("New food \"Kefir\"").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Kefir"), vm.state.value.meal.components.map { it.nameText })
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    fun theClearButtonEmptiesTheQuery() {
        composeRule.showComposerSheet(viewModel())
        openSearch()
        typeQuery("bre")
        awaitText("New food")

        composeRule.onNodeWithContentDescription("Clear").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("New food", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Meal details").assertCountEquals(0)
    }

    @Test
    fun aRowIsAButtonWithItsTitleAndSubtitleReadTogether() {
        composeRule.showComposerSheet(viewModel())
        openSearch()
        typeQuery("bre")
        awaitText("Food library")

        val node = composeRule.onNode(hasText("Bread") and hasText("Food library", substring = true))
        node.assertIsDisplayed()
        assertEquals(Role.Button, node.fetchSemanticsNode().config[SemanticsProperties.Role])
    }

    @Test
    fun libraryRowsShowGramComponentsPer100g() {
        composeRule.showComposerSheet(viewModel())
        openSearch()
        typeQuery("ri")

        awaitText("Food library · per 100 g: C 28 · P 2.7 · F 0.3")
    }

    @Test
    @Config(fontScale = 1.5f)
    fun longRowsAndTheNewFoodRowWrapAtOnePointFiveFontScale() {
        meals.seed(pastMeal(text = "Porridge with oats, banana, honey and walnuts for a long breakfast"))
        composeRule.showComposerSheet(viewModel())
        openSearch()
        typeQuery("porridge")
        awaitText("Porridge with oats")

        composeRule.onNodeWithText("Porridge with oats, banana, honey and walnuts for a long breakfast")
            .assertIsDisplayed()
        composeRule.onNodeWithText("New food \"porridge\"").assertIsDisplayed()
    }

    @Test
    fun theSavedTextIsBuiltFromTheComponentNamesWhenNoNameIsTyped() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        vm.addSliceComponent(name = "Oats", count = "2", carbs = "10", protein = "3", fat = "1")
        vm.mealForm.onComponentCollapsed()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Edit the meal name").performScrollTo().assertIsDisplayed()
        vm.mealForm.onSaveClicked()
        composeRule.waitForIdle()

        assertEquals("Oats", meals.inserted.single().meal.text)
    }

    private companion object {
        const val ENTRY = "Find or describe a dish"
        const val ENTRY_MORE = "Add more"
        const val TIMEOUT_MS = 5_000L
    }
}
