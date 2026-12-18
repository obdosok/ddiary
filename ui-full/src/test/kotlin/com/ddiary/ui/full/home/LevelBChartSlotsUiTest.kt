package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TimeInRange
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LevelBChartSlotsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun nullStateLeavesEverySlotNeutral() {
        var captured: ChartSlots? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val colors = rememberRangeColors()
                captured = rememberLevelBChartSlots(null, colors, formatter, DisplayUnit.MG_DL)
            }
        }
        composeRule.waitForIdle()

        val slots = assertNotNull(captured)
        assertNull(slots.lineStyle)
        assertNull(slots.background)
        assertNull(slots.headerTrailing)
        assertNull(slots.headerMeta)
        assertNull(slots.extraTiles)
    }

    @Test
    fun stateFillsTheSlotsAndRendersBadgeTrendMetaAndTile() {
        val state = LevelBHomeState(
            range = TargetRange.DEFAULT,
            status = RangeStatus.BELOW,
            trend = GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING),
            timeInRange = TimeInRange.Measured(percent = 88, coverage = 0.8),
        )
        var captured: ChartSlots? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val colors = rememberRangeColors()
                val slots = rememberLevelBChartSlots(state, colors, formatter, DisplayUnit.MG_DL)
                captured = slots
                Column {
                    slots.headerTrailing?.invoke()
                    slots.headerDelta?.invoke()
                    slots.headerMeta?.invoke()
                    slots.extraTiles?.invoke()
                }
            }
        }
        composeRule.waitForIdle()

        val slots = assertNotNull(captured)
        assertNotNull(slots.lineStyle)
        assertTrue(slots.background is RangeBandLayer)
        assertNotNull(slots.headerTrailing)
        assertNotNull(slots.headerDelta)
        assertNotNull(slots.headerMeta)
        assertNotNull(slots.extraTiles)
        composeRule.onNodeWithText("\u25BC Low").assertIsDisplayed()
        composeRule.onNodeWithText("\u2197").assertIsDisplayed()
        composeRule.onNodeWithText("+4 in 5 min").assertIsDisplayed()
        composeRule.onNodeWithText("+4\u00A0mg/dL").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("rising, plus 4 in 5 minutes, app-computed").assertIsDisplayed()
        composeRule.onNodeWithText("app-computed trend").assertIsDisplayed()
        composeRule.onNodeWithText("88%", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("70\u2013180", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Time in range, last 24 hours, 88 percent, range 70 to 180 mg/dL",
        ).assertIsDisplayed()
    }
}
