package com.ddiary.ui.screen.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.domain.SourceId
import com.ddiary.ui.extension.LocalHeaderSourceLabel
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
class HomeHeaderSourceLabelUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun withoutTheSlotAnOtherSourceShowsOnlyTheAge() {
        showHeader(otherReading(SourceId.CGM_DIRECT), sourceLabel = null)
        openInfo()
        composeRule.onNodeWithText("3 min ago").assertIsDisplayed()
    }

    @Test
    fun slotLabelReplacesTheAgeLineForItsSourceAndGetsTheAgeText() {
        val ages = mutableListOf<String>()
        showHeader(
            otherReading(SourceId.CGM_DIRECT),
            sourceLabel = { sourceId, age ->
                ages += age
                if (sourceId == SourceId.CGM_DIRECT) "Libre 2 · factory · $age ago" else null
            },
        )
        openInfo()
        composeRule.onNodeWithText("Libre 2 · factory · 3 min ago").assertIsDisplayed()
        assertEquals("3 min", ages.last())
    }

    @Test
    fun slotReturningNullFallsBackToTheAgeLine() {
        showHeader(otherReading(SourceId.NIGHTSCOUT), sourceLabel = { _, _ -> null })
        openInfo()
        composeRule.onNodeWithText("3 min ago").assertIsDisplayed()
    }

    @Test
    fun companionKeepsItsOwnLabelEvenWithASlot() {
        showHeader(
            otherReading(SourceId.LOCAL_COMPANION).copy(source = HomeHeaderSource.COMPANION),
            sourceLabel = { _, age -> "slot $age" },
        )
        openInfo()
        composeRule.onNodeWithText("Companion · 3 min ago").assertIsDisplayed()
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

    private fun showHeader(
        reading: HomeHeaderReading,
        sourceLabel: (@Composable (SourceId, String) -> String?)?,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                CompositionLocalProvider(LocalHeaderSourceLabel provides sourceLabel) {
                    glucoseHeader(reading = reading, showNoReading = false)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
