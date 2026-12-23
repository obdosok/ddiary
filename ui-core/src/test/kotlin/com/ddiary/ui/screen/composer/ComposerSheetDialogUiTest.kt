package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerSheetDialogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun outOfRangeValueShowsTheNeutralConfirmationDialog() {
        val repository = FakeGlucoseRepository()
        composeRule.showComposerSheet(
            createComposerViewModel(repository = repository).apply { onOpened() },
        )
        composeRule.enterGlucoseValue("29")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Outside usual range").assertIsDisplayed()
        composeRule.onNodeWithText("Value is outside the usual range 30\u2013500\u00A0mg/dL. Save anyway?")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Save anyway").assertIsDisplayed()
        // The dialog's Cancel beside the sheet's close button.
        composeRule.onAllNodesWithText("Cancel").assertCountEquals(1)
        composeRule.onNodeWithContentDescription("Cancel").assertExists()
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun invalidValueShowsTheInlineMessage() {
        composeRule.showComposerSheet()
        composeRule.enterGlucoseValue("abc")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Enter a number.").assertIsDisplayed()
        composeRule.onNodeWithText("Outside usual range").assertDoesNotExist()
    }
}
