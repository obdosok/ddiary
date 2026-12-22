package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.diary.HistoryRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HistoryActivityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val start = historyEpochMs(2026, 12, 14, 8, 0)
    private val edited = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private val shownOnChart = mutableListOf<EventTime>()
    private val recordClicks = mutableListOf<String>()

    @Test
    fun rowShowsTypeRangeDurationAndIntensity() {
        show()

        composeRule.onNodeWithText("Running").assertIsDisplayed()
        composeRule.onNodeWithText("30 min · Moderate").assertIsDisplayed()
        val formatter = historyDisplay().insulinFormatter
        val from = formatter.formatTime(EventTime(start, 0))
        val to = formatter.formatTime(EventTime(start + 1_800_000L, 0))
        val range = "$from–$to"
        composeRule.onNodeWithText(range).assertIsDisplayed()
    }

    @Test
    fun manualSessionOpensTheEditorAndNeverTheDetails() {
        show()

        composeRule.onNodeWithText("Running").performClick()

        assertEquals(listOf("manual"), edited)
        assertEquals(emptyList(), recordClicks)
        assertFalse(detailsShown())
    }

    @Test
    fun importedSessionOpensReadOnlyDetailsWithDeleteOnly() {
        show()

        composeRule.onNodeWithText("Walking").performClick()

        assertEquals(emptyList(), edited)
        composeRule.onNodeWithText("Source: Health Connect").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("imported"), deleted)
        assertFalse(detailsShown())
    }

    @Test
    fun importedDetailsShowOnChartAtTheSessionStart() {
        show()

        composeRule.onNodeWithText("Walking").performClick()
        composeRule.onNodeWithText("Show on chart").performClick()

        assertEquals(listOf(EventTime(start - 3_600_000L, 0)), shownOnChart)
        assertFalse(detailsShown())
    }

    @Test
    fun rowsAreInertWhereTheAppWiresNoActivityActions() {
        show(withActions = false)

        composeRule.onNodeWithText("Walking").performClick()

        assertEquals(emptyList(), edited)
        assertFalse(detailsShown())
    }

    private fun detailsShown(): Boolean =
        composeRule.onAllNodes(hasText("Source: ", substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun show(withActions: Boolean = true) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                historyScreen(
                    state = state(),
                    actions = HistoryActions(
                        onRetryLoad = {},
                        onLoadEarlier = {},
                        onSearchQueryChanged = {},
                        activity = HistoryActivityActions(edited::add, deleted::add, shownOnChart::add)
                            .takeIf { withActions },
                    ),
                    contentPadding = PaddingValues(),
                    onRecordClick = recordClicks::add,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun state(): HistoryUiState {
        val display = historyDisplay()
        val manual = historyActivity("manual", start, intensity = ActivityIntensity.MODERATE)
        val imported = historyActivity(
            "imported",
            start - 3_600_000L,
            type = ActivityType.WALKING,
            source = SourceId.HEALTH_CONNECT,
        )
        return HistoryUiState(
            isLoading = false,
            days = listOf(
                HistoryDayUi(
                    localEpochDay = 20_800,
                    title = HistoryDayTitle.Today,
                    rows = listOf(manual, imported).map {
                        mapActivityRow(HistoryRecord.Activity(it), display)
                    },
                ),
            ),
        )
    }
}
