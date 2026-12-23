package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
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
import kotlin.test.assertNotNull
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
class ComposerMealComponentSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun showWithOats(): ComposerViewModel {
        val viewModel = createComposerViewModel().apply { onOpened() }
        composeRule.showComposerSheet(viewModel)
        viewModel.mealForm.onComponentAdded("Oats")
        composeRule.waitForIdle()
        return viewModel
    }

    private fun typeInto(label: String, value: String) {
        composeRule.onNode(hasSetTextAction() and hasContentDescription(label))
            .performScrollTo()
            .performTextInput(value)
        composeRule.waitForIdle()
    }

    private fun done() {
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun aRowTapOpensTheComponentSheetAndDoneReturnsToTheMeal() {
        val viewModel = showWithOats()
        composeRule.onNodeWithText("NUTRITION PER").assertIsDisplayed()
        done()
        assertNull(viewModel.state.value.meal.expandedKey)
        composeRule.onNodeWithText("NUTRITION PER").assertDoesNotExist()

        composeRule.onComponentRow("Oats").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(viewModel.state.value.meal.components.single().key, viewModel.state.value.meal.expandedKey)
        composeRule.onNodeWithText("NUTRITION PER").assertIsDisplayed()
        composeRule.onNodeWithText("‹ Meal").assertIsDisplayed()
    }

    @Test
    fun theComponentTotalsLineShowsOnlyWhenItDiffersFromTheMacroCards() {
        showWithOats()
        typeInto("Carbs, g", "45")
        typeInto("Protein, g", "12")
        typeInto("Fat, g", "9")

        composeRule.onNodeWithText("This component: C 45 g · P 12 g · F 9 g · 309 kcal").assertIsDisplayed()
    }

    @Test
    fun theComponentTotalsLineNamesAWholeMealFactorOtherThanOne() {
        val viewModel = showWithOats()
        typeInto("Carbs, g", "45")
        typeInto("Protein, g", "12")
        typeInto("Fat, g", "9")

        viewModel.mealForm.onPortionFactorChanged(2.0)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("This component with ×2 for the whole meal: C 90 g · P 24 g · F 18 g · 618 kcal")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun editsInTheSheetShowOnTheRowAndInTheTotals() {
        val viewModel = showWithOats()

        typeInto("Carbs, g", "45")
        typeInto("Protein, g", "12")
        typeInto("Fat, g", "9")
        composeRule.onNodeWithText("This component: C 45 g · P 12 g · F 9 g · 309 kcal").assertIsDisplayed()
        done()

        composeRule.onNodeWithText("C 45 g").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("309") and hasText("kcal")).assertIsDisplayed()
        assertEquals("45", viewModel.state.value.meal.components.single().carbsText)
    }

    @Test
    fun removeFromMealRemovesTheComponentAndClosesTheSheet() {
        val viewModel = showWithOats()

        composeRule.onNodeWithContentDescription("Remove Oats").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(viewModel.state.value.meal.components.isEmpty())
        assertNull(viewModel.state.value.meal.expandedKey)
        composeRule.onNodeWithText("NUTRITION PER").assertDoesNotExist()
    }

    @Test
    fun doneKeepsTheEditsOfTheName() {
        val viewModel = showWithOats()

        composeRule.onNode(hasSetTextAction() and hasText("Oats")).performTextReplacement("Rolled oats")
        done()

        assertEquals("Rolled oats", viewModel.state.value.meal.components.single().nameText)
        composeRule.onComponentRow("Rolled oats").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backReturnsToTheMealKeepingTheEditsAndTheComposerOpen() {
        val viewModel = showWithOats()
        typeInto("Carbs, g", "30")

        composeRule.backOnTheLatestDialog()

        assertNull(viewModel.state.value.meal.expandedKey)
        assertTrue(viewModel.state.value.isOpen)
        assertEquals("30", viewModel.state.value.meal.components.single().carbsText)
        composeRule.onComponentRow("Oats").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theBackButtonOfThePageReturnsToTheMeal() {
        val viewModel = showWithOats()

        composeRule.onNodeWithText("‹ Meal").performClick()
        composeRule.waitForIdle()

        assertNull(viewModel.state.value.meal.expandedKey)
        assertNotNull(viewModel.state.value.meal.components.singleOrNull())
    }

    @Test
    fun aValidationErrorShowsOnTheComponentRow() {
        val viewModel = showWithOats()
        done()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        assertNotNull(viewModel.state.value.meal.expandedKey)
        done()

        composeRule.onAllNodesWithText("Enter a number.").assertCountEquals(1)
        composeRule.onNodeWithText("Enter a number.").performScrollTo().assertIsDisplayed()
        // The component row and the footer summary both say it.
        composeRule.onAllNodesWithText("Carbs not set").assertCountEquals(2)
    }
}
