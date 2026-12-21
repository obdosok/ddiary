package com.ddiary.ui.full.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.insights.TimeInRange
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
class TimeInRangeTileUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loadingShowsAnEmptyTileWithNoSpinner() {
        showTile(null)

        composeRule.onNodeWithContentDescription("TIR 24 h").assertIsDisplayed()
        composeRule.onNodeWithText("TIR 24 h", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("—", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("70–180", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("88%", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun noDataShowsADash() {
        showTile(TimeInRange.NoData)

        composeRule.onNodeWithContentDescription("TIR 24 h").assertIsDisplayed()
        composeRule.onNodeWithText("—", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("TIR 24 h", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun measuredShowsThePercentTheRangeAndTheSpokenRangeAndUnit() {
        showTile(TimeInRange.Measured(percent = 88, coverage = 0.70))

        composeRule.onNodeWithContentDescription(
            "Time in range, last 24 hours, 88 percent, range 70 to 180 mg/dL",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("88%", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("70–180", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("data 70%", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun coverageBelowSeventyPercentShowsTheFlooredCoverageMeta() {
        showTile(TimeInRange.Measured(percent = 88, coverage = 0.696))

        composeRule.onNodeWithText("data 69%", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("70–180", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Time in range, last 24 hours, 88 percent, range 70 to 180 mg/dL",
        ).assertIsDisplayed()
    }

    @Test
    fun measuredShowsTheTimeBelowRangeAsAWholePercent() {
        showTile(TimeInRange.Measured(percent = 88, coverage = 0.9, belowShare = 0.02))

        composeRule.onNodeWithText("below 2%", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun noBelowLineWhenTheCoverageLineReplacesTheRange() {
        showTile(TimeInRange.Measured(percent = 88, coverage = 0.45, belowShare = 0.02))

        composeRule.onNodeWithText("data 45%", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("below", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theBelowLineShowsAtTheCoverageThreshold() {
        showTile(TimeInRange.Measured(percent = 88, coverage = 0.70, belowShare = 0.02))

        composeRule.onNodeWithText("below 2%", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun noBelowLineWhileLoading() {
        showTile(null)
        composeRule.onNodeWithText("below", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun noBelowLineWithNoData() {
        showTile(TimeInRange.NoData)
        composeRule.onNodeWithText("below", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    private fun showTile(tir: TimeInRange?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                timeInRangeTile(
                    tir = tir,
                    rangeText = "70–180",
                    rangeDescription = "70 to 180 mg/dL",
                )
            }
        }
        composeRule.waitForIdle()
    }
}
