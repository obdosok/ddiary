package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.insights.RangeStatus
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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

    @Test
    fun aboveAddsItsSpokenStatusToAMergedHeader() {
        showBadgeInMergedHeader(RangeStatus.ABOVE)

        val descriptions = mergedHeaderDescriptions()
        assertTrue("high" in descriptions)
    }

    @Test
    fun belowAddsItsSpokenStatusToAMergedHeader() {
        showBadgeInMergedHeader(RangeStatus.BELOW)

        val descriptions = mergedHeaderDescriptions()
        assertTrue("low" in descriptions)
    }

    @Test
    fun noStatusAddsNoSpokenRangeStatusToAMergedHeader() {
        showBadgeInMergedHeader(null)

        assertEquals(listOf("x"), mergedHeaderDescriptions())
    }

    @Test
    fun inRangeAddsNoSpokenRangeStatusToAMergedHeader() {
        showBadgeInMergedHeader(RangeStatus.IN_RANGE)

        assertEquals(listOf("x"), mergedHeaderDescriptions())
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

    private fun showBadgeInMergedHeader(status: RangeStatus?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(
                    Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "x"
                    },
                ) {
                    rangeBadge(status)
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun mergedHeaderDescriptions(): List<String> =
        composeRule.onNodeWithContentDescription("x").fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
}
