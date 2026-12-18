package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.Test

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealFormPolishUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test
    fun theDescriptionFieldHasNoInnerLabelOnlyAPlaceholderUnderTheCaption() {
        composeRule.showComposerSheet()

        composeRule.onNodeWithText("WHAT YOU ATE").assertIsDisplayed()
        composeRule.onAllNodesWithText("What did you eat").assertCountEquals(0)
        composeRule.onNode(hasSetTextAction()).assertIsDisplayed()
        composeRule.onNodeWithText("For example: 2 cheese sandwiches").assertIsDisplayed()
    }

    @Test
    fun theSearchFieldHasOnlyAPlaceholder() {
        composeRule.showComposerSheet()

        composeRule.onNodeWithText("+ Component").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("COMPONENT").assertIsDisplayed()
        composeRule.onAllNodesWithText("Food: bread, banana, rice…").assertCountEquals(1)
    }

    @Test
    fun theTypeTabsAreRadioButtonsWithOneSelectedAndAFullTouchTarget() {
        composeRule.showComposerSheet()

        composeRule.onNodeWithText("Meal").assert(radioButton).assertIsSelected().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Insulin").assert(radioButton).assertIsNotSelected()
        composeRule.onNodeWithText("Glucose").assert(radioButton).assertIsNotSelected()

        composeRule.onNodeWithText("Insulin").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Insulin").assertIsSelected()
        composeRule.onNodeWithText("Meal").assertIsNotSelected()
    }

    @Test
    fun theDetailsRowSummaryIsLiveAndTheDurationSegmentsAreRadioButtons() {
        composeRule.showComposerSheet()

        composeRule.onNodeWithText("portion ×1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Meal details").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("More portions").performScrollTo().performClick()
        composeRule.onNodeWithText("at once").performScrollTo().assert(radioButton).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("at once").assertIsSelected()
        composeRule.onNodeWithText("portion ×1.5 · ate at once").assertIsDisplayed()
        composeRule.onNodeWithText("~15 min").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("portion ×1.5 · over ~15 min").assertIsDisplayed()
    }
}
