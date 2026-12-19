package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.SourceId
import com.ddiary.ui.extension.HeaderSourceLink
import com.ddiary.ui.extension.LocalHeaderSourceLink
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeaderSourceLinkUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun withoutTheSlotThePopupHasNoLink() {
        showHeader(otherReading(SourceId.CGM_DIRECT), link = null)
        openInfo()
        composeRule.onNodeWithText("3 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Sensor").assertDoesNotExist()
    }

    @Test
    fun slotLinkShowsForItsSourceAndOpensItsTargetAndClosesThePopup() {
        var opened = 0
        showHeader(
            otherReading(SourceId.CGM_DIRECT),
            link = { sourceId ->
                if (sourceId == SourceId.CGM_DIRECT) HeaderSourceLink("Sensor") { opened += 1 } else null
            },
        )
        openInfo()
        composeRule.onNodeWithText("Sensor").assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, opened)
        composeRule.onNodeWithText("3 min ago").assertDoesNotExist()
    }

    @Test
    fun slotReturningNullShowsNoLink() {
        showHeader(otherReading(SourceId.NIGHTSCOUT), link = { _ -> null })
        openInfo()
        composeRule.onNodeWithText("3 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("Sensor").assertDoesNotExist()
    }

    @Test
    fun companionReadingsGetNoLink() {
        showHeader(
            otherReading(SourceId.LOCAL_COMPANION).copy(source = HomeHeaderSource.COMPANION),
            link = { _ -> HeaderSourceLink("Sensor") {} },
        )
        openInfo()
        composeRule.onNodeWithText("Sensor").assertDoesNotExist()
    }

    private fun openInfo() {
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
    }

    private fun otherReading(sourceId: SourceId) = HomeHeaderReading(
        valueText = "124",
        unitText = "mg/dL",
        age = HomeAge.Minutes(3),
        isOutOfRange = false,
        source = HomeHeaderSource.OTHER,
        sourceId = sourceId,
    )

    private fun showHeader(reading: HomeHeaderReading, link: (@Composable (SourceId) -> HeaderSourceLink?)?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                CompositionLocalProvider(LocalHeaderSourceLink provides link) {
                    glucoseHeader(reading = reading, showNoReading = false)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
