package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// T10.89 (UI spec 0003 section 2a "Compact form", UI spec 0013 "Compact head").
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealCompactUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()

    private fun viewModel(): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(meal = meals)).apply { onOpened() }

    private fun top(text: String) = composeRule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    private fun assertNoText(vararg texts: String) =
        texts.forEach { composeRule.onAllNodesWithText(it).assertCountEquals(0) }

    private fun assertClose() = composeRule.onNodeWithContentDescription(CLOSE).assertIsDisplayed()

    private fun openEditor(vm: ComposerViewModel, stored: com.ddiary.diary.MealReading) {
        composeRule.showComposerSheet(vm)
        composeRule.runOnIdle { vm.openMeal(stored, meals) }
        composeRule.waitForIdle()
    }

    @Test
    fun theEmptyFormHasTabsAndCloseThenTheFieldThenTheTime() {
        composeRule.showComposerSheet(viewModel())

        assertNoText("New entry", "Cancel")
        assertClose()
        composeRule.onNodeWithText("Insulin").assertIsDisplayed()
        assertTrue(top("Insulin") < top(ENTRY))
        assertTrue(top(ENTRY) < top("Now"))
    }

    @Test
    fun theFormWithAComponentHasTheTotalAsItsHeadAndNoTabs() {
        composeRule.showComposerSheet(viewModel().withOneComponent("Kefir"))

        assertNoText("Insulin", "Glucose", "New entry", ENTRY)
        assertClose()
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        assertTrue(composeRule.onNodeWithTag(MEAL_TOTAL_TAG).fetchSemanticsNode().positionInRoot.y < top("Now"))
        composeRule.onNodeWithText("Add more").assertIsDisplayed()
        composeRule.onAllNodesWithText("Add more").assertCountEquals(1)
    }

    @Test
    fun theTotalShowsCarbsProteinFatAndKcal() {
        val vm = viewModel()
        vm.addSliceComponent(name = "Oats", count = "2", carbs = "10", protein = "3", fat = "1")
        vm.mealForm.onComponentCollapsed()
        composeRule.showComposerSheet(vm)

        composeRule.onNodeWithText("20 g carbs").assertIsDisplayed()
        composeRule.onNode(hasText("6") and hasText("protein")).assertIsDisplayed()
        composeRule.onNode(hasText("2") and hasText("fat")).assertIsDisplayed()
        composeRule.onNode(hasText("122") and hasText("kcal")).assertIsDisplayed()
        composeRule.onNodeWithText("P 6 · F 2", substring = true).assertIsDisplayed()
    }

    @Test
    fun aComponentWithoutValuesHasNoMacrosAndTheTotalSaysCarbsNotSet() {
        composeRule.showComposerSheet(viewModel().withOneComponent("Kefir"))

        composeRule.onAllNodesWithText("Carbs not set").assertCountEquals(2)
        assertNoText("protein", "fat", "kcal")
        composeRule.onAllNodesWithText("P ", substring = true).assertCountEquals(0)
    }

    @Test
    fun theSavedMealEditorHasTheTotalHeadAndAddMore() {
        openEditor(viewModel(), storedMeal(text = "Lunch", components = listOf(historyOats())))

        assertNoText("Insulin", "Edit", ENTRY)
        assertClose()
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Add more").assertExists()
    }

    @Test
    fun aTitleOnlyMealInTheEditorShowsEditInPlaceOfTheTotal() {
        openEditor(viewModel(), storedMeal(text = "Borscht", components = emptyList()))

        composeRule.onNodeWithText("Edit").assertIsDisplayed()
        assertClose()
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertDoesNotExist()
        composeRule.onNode(hasSetTextAction() and hasText("Borscht")).assertIsDisplayed()
        assertNoText("Insulin", "Add more")
    }

    @Test
    fun aNewInsulinRecordKeepsTheTabsAndTheCloseButton() {
        composeRule.showComposerSheet(viewModel())

        composeRule.selectInsulinTab()

        assertClose()
        composeRule.onNodeWithText("Meal").assertIsDisplayed()
        assertNoText("New entry")
    }

    @Test
    fun closeAsksBeforeInputOfAnotherTabIsLost() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        composeRule.enterGlucoseValue("110")
        composeRule.selectMealTab()
        composeRule.runOnIdle { vm.withOneComponent("Kefir") }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(CLOSE).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertTrue(vm.state.value.isOpen)
    }

    @Test
    fun addMoreOpensTheSearchWithTheFieldFocusedAndTheBackArrowReturns() {
        val vm = viewModel().withOneComponent("Kefir")
        composeRule.showComposerSheet(vm)

        composeRule.onNodeWithText("Add more").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction()).assertIsFocused().assertIsDisplayed()
        assertNoText("Kefir", "Save", "Now")
        composeRule.onAllNodesWithContentDescription(CLOSE).assertCountEquals(0)

        composeRule.onNode(hasSetTextAction()).performTextInput("por")
        composeRule.onNodeWithContentDescription(BACK).performClick()
        composeRule.waitForIdle()

        assertTrue(vm.state.value.isOpen)
        assertEquals("", vm.state.value.meal.search.query)
        composeRule.onComponentRow("Kefir").assertExists()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun systemBackReturnsFromTheSearchWithoutClosingTheSheet() {
        val vm = viewModel().withOneComponent("Kefir")
        composeRule.showComposerSheet(vm)
        composeRule.onNodeWithText("Add more").performClick()
        composeRule.waitForIdle()

        composeRule.backOnTheLatestDialog()

        assertTrue(vm.state.value.isOpen)
        assertTrue(!vm.state.value.meal.search.active)
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun theEmptyFormsSearchHasTheBackArrowToo() {
        composeRule.showComposerSheet(viewModel())

        composeRule.onNode(hasSetTextAction()).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(BACK).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun aTotalHeadWithoutValuesIsNotAButton() {
        composeRule.showComposerSheet(viewModel().withOneComponent("Kefir"))

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertHasNoClickAction()
    }

    private companion object {
        const val ENTRY = "Find or describe a dish"
        const val CLOSE = "Cancel"
        const val BACK = "Back to the meal"
    }
}
