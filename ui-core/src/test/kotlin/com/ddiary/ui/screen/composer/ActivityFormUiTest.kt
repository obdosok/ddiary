package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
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
class ActivityFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun showActivityTab(): ComposerViewModel {
        val repository = FakeComposerActivityRepository()
        val viewModel = composeRule.showComposerSheet(
            createActivityViewModel(repository).apply { onOpened() },
        )
        composeRule.onNodeWithText("Activity").performClick()
        composeRule.waitForIdle()
        return viewModel
    }

    @Test
    fun theFourthTabShowsTheFormWithItsDefaults() {
        showActivityTab()
        composeRule.onNodeWithText("Walking").assertIsSelected()
        composeRule.onNodeWithText("30 min").assertIsSelected()
        composeRule.onNodeWithText("until 12:30", substring = true).assertExists()
        composeRule.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun anOutOfRangeDurationShowsTheErrorAndDisablesSave() {
        val viewModel = showActivityTab()
        composeRule.onNode(hasSetTextAction() and hasText("30")).performTextReplacement("721")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Enter 1 to 720 minutes").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsNotEnabled()
        assertEquals("721", viewModel.activityState.values.durationText)
    }

    @Test
    fun aDurationChipSelectsItself() {
        showActivityTab()
        composeRule.onNodeWithText("60 min").performClick()
        composeRule.onNodeWithText("60 min").assertIsSelected()
        composeRule.onNodeWithText("until 12:30", substring = true).assertExists()
    }

    @Test
    fun allSevenTypesAreOffered() {
        showActivityTab()
        listOf("Walking", "Running", "Cycling", "Swimming", "Strength", "Interval training", "Other").forEach {
            assertEquals(1, composeRule.onAllNodesWithText(it).fetchSemanticsNodes().size, it)
        }
    }
}
