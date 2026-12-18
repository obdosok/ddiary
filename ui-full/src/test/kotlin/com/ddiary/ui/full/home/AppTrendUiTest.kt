package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.theme.DdiaryTheme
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
class AppTrendUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun trendIsHiddenWhenNull() {
        showTrend(null, "+4", "4")

        composeRule.onNodeWithText("marker").assertIsDisplayed()
        composeRule.onNodeWithText("\u2197").assertDoesNotExist()
        composeRule.onNodeWithText("+4").assertDoesNotExist()
    }

    @Test
    fun risingShowsTheArrowAndItsSpokenDescriptionWithTheDeltaOnItsOwnLine() {
        showTrend(GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING), "+4", "4")

        composeRule.onNodeWithText("\u2197").assertIsDisplayed()
        composeRule.onNodeWithText("+4").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("rising, plus 4 in 5 minutes, app-computed").assertIsDisplayed()
    }

    @Test
    fun fallingShowsTheArrowAndItsSpokenDescriptionWithTheDeltaOnItsOwnLine() {
        showTrend(GlucoseTrend(delta5MgDl = -12.0, arrow = TrendArrow.FALLING), "\u221212", "12")

        composeRule.onNodeWithText("\u2198").assertIsDisplayed()
        composeRule.onNodeWithText("\u221212").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("falling, minus 12 in 5 minutes, app-computed").assertIsDisplayed()
    }

    @Test
    fun arrowIsAboutTheHeightOfTheValueCapitals() {
        showTrend(GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING), "+4", "4")

        val arrow = composeRule.onNodeWithText("\u2197").fetchSemanticsNode().boundsInRoot
        val minCapitalHeight = with(composeRule.density) { 30.dp.toPx() }
        assertTrue(
            arrow.height >= minCapitalHeight,
            "arrow height ${arrow.height} must be about the value capitals ($minCapitalHeight)",
        )
    }

    @Test
    fun deltaLineShowsTheUnitlessSignedDeltaAndIsHiddenWithoutATrend() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Column {
                    appTrendDelta(GlucoseTrend(delta5MgDl = -12.0, arrow = TrendArrow.FALLING), "\u221212")
                    appTrendDelta(null, "+9")
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("\u221212 in 5 min").assertIsDisplayed()
        composeRule.onNodeWithText("+9 in 5 min").assertDoesNotExist()
    }

    @Test
    fun metaNamesTheAppComputedTrendAsASinglePopupLine() {
        showMeta(GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING))

        composeRule.onNodeWithText("app-computed trend").assertIsDisplayed()
        composeRule.onNodeWithText(" \u00B7 ").assertDoesNotExist()
    }

    @Test
    fun metaIsHiddenWhenNull() {
        showMeta(null)

        composeRule.onNodeWithText("marker").assertIsDisplayed()
        composeRule.onNodeWithText("app-computed trend").assertDoesNotExist()
    }

    private fun showTrend(trend: GlucoseTrend?, deltaText: String, deltaMagnitudeText: String) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Column {
                    Text("marker")
                    appTrend(trend, deltaText, deltaMagnitudeText)
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun showMeta(trend: GlucoseTrend?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Column {
                    Text("marker")
                    appTrendMeta(trend)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
