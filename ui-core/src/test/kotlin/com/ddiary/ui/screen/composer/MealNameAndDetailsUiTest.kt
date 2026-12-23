package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// T10.86 (UI spec 0003 section 2a): the name row in the form and the Meal details window.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealNameAndDetailsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(): ComposerViewModel =
        composeRule.showComposerSheet(createComposerViewModel().apply { onOpened() }.withOneComponent("Oats"))

    private fun openName() {
        composeRule.onNodeWithContentDescription("Edit the meal name").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun assertNameClosed() {
        composeRule.onNodeWithContentDescription("Edit the meal name").assertExists()
    }

    private fun openDetails() {
        composeRule.onNodeWithText("Meal details").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun theNameRowShowsTheAutomaticNameAndATapOpensTheFocusedField() {
        show()
        composeRule.onNodeWithText("Name").assertIsDisplayed()
        composeRule.onNodeWithTag(MEAL_NAME_TAG, useUnmergedTree = true).assertTextEquals("Oats")

        openName()

        composeRule.onNode(hasSetTextAction() and androidx.compose.ui.test.hasTestTag(MEAL_NAME_TAG))
            .assertIsFocused()
    }

    @Test
    fun doneKeepsTheTypedNameAndClosesTheField() {
        val vm = show()
        openName()
        composeRule.onNodeWithTag(MEAL_NAME_TAG).performTextInput("Breakfast")
        composeRule.onNodeWithTag(MEAL_NAME_TAG).performImeAction()
        composeRule.waitForIdle()

        assertNameClosed()
        composeRule.onNodeWithText("Breakfast").assertIsDisplayed()
        assertEquals("Breakfast", vm.state.value.meal.description)
    }

    @Test
    fun anEmptiedNameFallsBackToTheAutomaticOne() {
        val vm = show()
        openName()
        composeRule.onNodeWithTag(MEAL_NAME_TAG).performTextInput("Breakfast")
        composeRule.onNodeWithTag(MEAL_NAME_TAG).performTextReplacement("")
        composeRule.onNodeWithTag(MEAL_NAME_TAG).performImeAction()
        composeRule.waitForIdle()

        assertEquals("", vm.state.value.meal.description)
        assertEquals("Oats", vm.state.value.meal.mealText())
    }

    @Test
    fun aTapElsewhereClosesTheNameField() {
        show()
        openName()

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).performClick()
        composeRule.waitForIdle()

        assertNameClosed()
    }

    @Test
    fun theDetailsWindowOpensAppliesChangesAtOnceAndDoneClosesIt() {
        val vm = show()
        composeRule.onAllNodesWithText("How long you ate").assertCountEquals(0)

        openDetails()
        composeRule.onNodeWithContentDescription("More portions").performClick()
        composeRule.onNodeWithText("~30 min").performClick()
        composeRule.waitForIdle()

        assertEquals(1.5, vm.state.value.meal.portionFactor)
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("More portions").assertCountEquals(0)
        composeRule.onNodeWithText("portion ×1.5 · over ~30 min").assertExists()
    }

    @Test
    fun backClosesTheDetailsWindowAndKeepsTheChange() {
        val vm = show()
        openDetails()
        composeRule.onNodeWithContentDescription("More portions").performClick()
        composeRule.waitForIdle()

        composeRule.backOnTheLatestDialog()

        composeRule.onAllNodesWithContentDescription("More portions").assertCountEquals(0)
        assertEquals(1.5, vm.state.value.meal.portionFactor)
        assertEquals(true, vm.state.value.isOpen)
    }

    @Test
    fun theOpenDetailsWindowSurvivesRecreation() {
        val vm = createComposerViewModel().apply { onOpened() }.withOneComponent("Oats")
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { DdiaryTheme(darkTheme = false) { composerSheet(vm) } }
        openDetails()

        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("More portions").assertIsDisplayed()
    }
}
