package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerSheetAccessibilityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun sheetControlsHaveLabelsContentDescriptionsAndTouchTargets() {
        composeRule.showComposerSheet(createComposerViewModel().apply { onOpened() }.withOneComponent())

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("30 minutes earlier").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("10 minutes earlier").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("10 minutes later").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("30 minutes later").assertIsDisplayed()

        assertTouchTarget(composeRule.onNodeWithContentDescription("Cancel"))
        assertTouchTarget(composeRule.onNodeWithText("Now"))
        assertTouchTarget(composeRule.onNodeWithContentDescription("30 minutes earlier"))
        assertTouchTarget(composeRule.onNodeWithContentDescription("10 minutes earlier"))
        assertTouchTarget(composeRule.onNodeWithContentDescription("10 minutes later"))
        assertTouchTarget(composeRule.onNodeWithContentDescription("30 minutes later"))
        composeRule.onNodeWithText("Add more")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Save")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsEqualTo(56.dp)

    }

    @Test
    fun theEmptyFormsTabsAndCloseButtonHaveTouchTargets() {
        composeRule.showComposerSheet()

        assertTouchTarget(composeRule.onNodeWithContentDescription("Cancel"))
        assertTouchTarget(composeRule.onNodeWithText("Meal"))
        assertTouchTarget(composeRule.onNodeWithText("Insulin"))
        assertTouchTarget(composeRule.onNodeWithText("Glucose"))

        composeRule.selectInsulinTab()
        composeRule.onNodeWithText("Dose").assertExists()
        assertTouchTarget(composeRule.onNode(hasSetTextAction() and hasText("Dose")))
    }

    @Test
    fun discardDialogActionsHaveLabelsAndTouchTargets() {
        composeRule.showComposerSheet()
        composeRule.enterGlucoseValue("124")
        composeRule.onNodeWithContentDescription("Cancel").performClick()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()
        composeRule.onNodeWithText("Keep editing").assertIsDisplayed()
        composeRule.onNodeWithText("Discard").assertIsDisplayed()
        assertTouchTarget(composeRule.onNodeWithText("Keep editing"))
        assertTouchTarget(composeRule.onNodeWithText("Discard"))
    }

    @Test
    fun outOfRangeDialogActionsHaveLabelsAndTouchTargets() {
        val repository = FakeGlucoseRepository()
        composeRule.showComposerSheet(
            createComposerViewModel(repository = repository).apply { onOpened() },
        )
        composeRule.enterGlucoseValue("29")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Outside usual range").assertIsDisplayed()
        composeRule.onNodeWithText("Save anyway").assertIsDisplayed()
        val dialogCancel = composeRule.onNode(
            hasText("Cancel") and hasAnyAncestor(hasAnyDescendant(hasText("Outside usual range"))),
        )
        dialogCancel.assertIsDisplayed()
        assertTouchTarget(composeRule.onNodeWithText("Save anyway"))
        assertTouchTarget(dialogCancel)
    }

    private fun assertTouchTarget(node: SemanticsNodeInteraction) {
        node.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }
}
