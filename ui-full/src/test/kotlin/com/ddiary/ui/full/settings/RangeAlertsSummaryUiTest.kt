package com.ddiary.ui.full.settings

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.TargetRange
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
class RangeAlertsSummaryUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theSummaryNamesTheRangeAndWhichAlertsAreOn() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Text(rangeAlertsSummary(TargetRange.DEFAULT, DisplayUnit.MG_DL, lowEnabled = true, highEnabled = false))
            }
        }
        composeRule.onNodeWithText("70–180 mg/dL · low: on · high: off").assertIsDisplayed()
    }
}
