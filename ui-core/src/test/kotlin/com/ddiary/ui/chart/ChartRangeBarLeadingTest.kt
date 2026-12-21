package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartRangeBarLeadingTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(leading: (@Composable () -> Unit)?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(Modifier.width(360.dp).testTag(ROOT)) {
                    chartRangeBar(
                        selectedSpan = null,
                        actions = ChartRangeBarActions(
                            onNow = {},
                            onJumpToDate = {},
                            onFullscreen = {},
                            leading = leading,
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun theDefaultRowHasNoLeadingControlAndKeepsTheThreeIconsAtTheEnd() {
        assertNull(ChartRangeBarActions().leading)
        assertNull(ChartForecastSlot().iconRowControl)
        assertNull(ChartForecastSlot().home)
        val slots = ChartSlots()
        assertSame(slots, slots.forHome())

        show(leading = null)

        val root = composeRule.onNodeWithTag(ROOT).getBoundsInRoot()
        val fullscreen = composeRule.onNodeWithContentDescription("Full screen").getBoundsInRoot()
        val now = composeRule.onNodeWithContentDescription("Back to now").getBoundsInRoot()
        assertTrue(fullscreen.right == root.right, "icons stay at the end of the row")
        assertTrue(now.left > root.left + ICON_DP.dp * 2, "nothing is added at the start")
    }

    @Test
    fun aLeadingControlSitsAtTheStartAndTheIconsKeepTheir44dpTargets() {
        show(leading = { Box(Modifier.size(width = 120.dp, height = 44.dp).testTag(LEADING)) })

        val root = composeRule.onNodeWithTag(ROOT).getBoundsInRoot()
        val leading = composeRule.onNodeWithTag(LEADING).getBoundsInRoot()
        val now = composeRule.onNodeWithContentDescription("Back to now").getBoundsInRoot()
        assertTrue(leading.left == root.left && leading.right <= now.left)
        listOf("Back to now", "Go to date", "Full screen").forEach {
            composeRule.onNodeWithContentDescription(it)
                .assertWidthIsAtLeast(ICON_DP.dp)
                .assertHeightIsAtLeast(ICON_DP.dp)
        }
    }

    private companion object {
        const val ROOT = "root"
        const val LEADING = "leading"
        const val ICON_DP = 44
    }
}
