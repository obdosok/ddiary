package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerSheetUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsTheInsulinAndGlucoseTabs() {
        composeRule.showComposerSheet()
        composeRule.onNodeWithText("New entry").assertIsDisplayed()
        composeRule.onNodeWithText("Glucose").assertIsDisplayed()
        composeRule.onNodeWithText("Insulin").assertExists()
        composeRule.onNodeWithText("Meal").assertDoesNotExist()
    }

    @Test
    fun earlierChipsAccumulateAndUpdateTheShownTime() {
        composeRule.showComposerSheet()
        composeRule.onNodeWithText("Now").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("60 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(11, 30))).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("30 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(11, 0))).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("10 minutes earlier").performClick()
        composeRule.onNodeWithText(todayLabel(LocalTime.of(10, 50))).assertIsDisplayed()
    }

    @Test
    fun dirtyCloseShowsTheDiscardDialogAndKeepEditingKeepsTheSheet() {
        composeRule.showComposerSheet()
        composeRule.enterGlucoseValue("124")
        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()

        composeRule.onNodeWithText("Keep editing").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        composeRule.onNodeWithText("New entry").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).assertTextContains("124")
    }

    @Test
    fun cleanCloseShowsNoDialog() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun saveShowsSavingAndIsDisabledWhileTheSaveRuns() {
        val repository = FakeGlucoseRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = composeRule.showComposerSheet(
            createComposerViewModel(repository = repository).apply { onOpened() },
        )
        composeRule.enterGlucoseValue("124")
        composeRule.onNodeWithText("Save").performClick()

        composeRule.onNodeWithText("Saving…").assertIsDisplayed()
        composeRule.onNodeWithText("Saving…").assertIsNotEnabled()

        gate.complete(Unit)
        composeRule.waitForIdle()
        assertFalse(viewModel.state.value.glucose.isSaving)
    }

    private fun todayLabel(time: LocalTime): String {
        val formatted = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(time)
        return "Today $formatted"
    }
}
