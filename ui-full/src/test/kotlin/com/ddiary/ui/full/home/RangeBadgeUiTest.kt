package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.insights.RangeStatus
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
class RangeBadgeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun badgeIsHiddenForNoStatus() {
        showBadge(null)

        composeRule.onNodeWithText("marker").assertIsDisplayed()
        composeRule.onNodeWithText("▼ Low").assertDoesNotExist()
        composeRule.onNodeWithText("▲ High").assertDoesNotExist()
    }

    @Test
    fun badgeIsHiddenInRange() {
        showBadge(RangeStatus.IN_RANGE)

        composeRule.onNodeWithText("marker").assertIsDisplayed()
        composeRule.onNodeWithText("▼ Low").assertDoesNotExist()
        composeRule.onNodeWithText("▲ High").assertDoesNotExist()
    }

    @Test
    fun belowShowsTheLowBadgeText() {
        showBadge(RangeStatus.BELOW)

        composeRule.onNodeWithText("▼ Low").assertIsDisplayed()
        composeRule.onNodeWithText("▲ High").assertDoesNotExist()
    }

    @Test
    fun aboveShowsTheHighBadgeText() {
        showBadge(RangeStatus.ABOVE)

        composeRule.onNodeWithText("▲ High").assertIsDisplayed()
        composeRule.onNodeWithText("▼ Low").assertDoesNotExist()
    }

    private fun showBadge(status: RangeStatus?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Column {
                    Text("marker")
                    rangeBadge(status)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
