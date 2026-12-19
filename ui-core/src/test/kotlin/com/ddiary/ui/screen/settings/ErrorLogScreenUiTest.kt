package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.common.RedactedError
import com.ddiary.common.Severity
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ErrorLogScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val error = RedactedError.fromLogged("com.example.BoomException", "frame one\nframe two")

    @Test
    fun aRowShowsLevelCodeRepeatCountOnlyAboveOneAndTheErrorType() {
        show(
            ErrorLogHarness(
                listOf(
                    logRecord(severity = Severity.ERROR, code = "ui.first_failed", repeatCount = 3, error = error),
                    logRecord(severity = Severity.WARN, code = "ui.second_failed"),
                ),
            ),
        )

        composeRule.onNodeWithText("ui.first_failed").assertIsDisplayed()
        composeRule.onNodeWithText("×3").assertIsDisplayed()
        composeRule.onNodeWithText("com.example.BoomException").assertIsDisplayed()
        composeRule.onNodeWithText(" · Error", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(" · Warning", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ui.second_failed").assertIsDisplayed()
        composeRule.onNodeWithText("×1").assertDoesNotExist()
    }

    @Test
    fun problemsHidesInfoUntilAllIsSelected() {
        show(ErrorLogHarness(listOf(logRecord(severity = Severity.INFO, code = "ui.info_event"))))

        composeRule.onNodeWithText("No entries.").assertIsDisplayed()
        composeRule.onNodeWithText("All").performClick()
        composeRule.onNodeWithText("ui.info_event").assertIsDisplayed()
    }

    @Test
    fun expandingARowShowsTraceDetailsAndShowThisTraceAddsAChipThatClears() {
        show(
            ErrorLogHarness(
                listOf(
                    logRecord(traceId = "abcdef12-xyz", code = "ui.one_failed", error = error),
                    logRecord(traceId = "other-1", code = "ui.two_failed"),
                ),
            ),
        )

        composeRule.onNodeWithText("ui.one_failed").performClick()
        composeRule.onNodeWithText("Trace ID: abcdef12-xyz").assertIsDisplayed()
        composeRule.onNodeWithText("frame one\nframe two").assertIsDisplayed()
        composeRule.onNodeWithText("Show this trace").performClick()
        composeRule.onNodeWithText("ui.two_failed").assertDoesNotExist()
        composeRule.onNodeWithText("Trace abcdef12").performClick()
        composeRule.onNodeWithText("ui.two_failed").assertIsDisplayed()
        composeRule.onNodeWithText("Problems").assertIsDisplayed()
    }

    @Test
    fun aReadFailureShowsTheMessageAndRetryReloads() {
        val harness = ErrorLogHarness(listOf(logRecord(code = "ui.after_retry")))
        harness.history.readFailure = IllegalStateException("disk")
        show(harness)

        composeRule.onNodeWithText("Couldn't read the log.").assertIsDisplayed()
        harness.history.readFailure = null
        composeRule.onNodeWithText("Try again").performClick()
        composeRule.waitUntil(5_000L) { harness.history.reads == 2 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ui.after_retry").assertIsDisplayed()
    }

    @Test
    fun anExportFailureShowsItsMessageAndNothingIsExportedBeforeTheTap() {
        val harness = ErrorLogHarness()
        harness.history.exportFailure = java.io.IOException("full")
        show(harness)
        assert(harness.history.exportedNames.isEmpty())

        composeRule.onNodeWithText("Share").performClick()
        composeRule.waitUntil(5_000L) { harness.history.exportedNames.size == 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Couldn't prepare the log file.").assertIsDisplayed()
    }

    private fun show(harness: ErrorLogHarness) {
        val viewModel = harness.viewModel()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                errorLogScreen(viewModel = viewModel, contentPadding = PaddingValues())
            }
        }
        composeRule.waitUntil(5_000L) { !viewModel.state.value.isLoading }
        composeRule.waitForIdle()
    }
}
