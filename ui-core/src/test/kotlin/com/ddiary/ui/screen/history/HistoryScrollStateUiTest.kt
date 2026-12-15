package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.ddiary.ui.component.TimelineRecordKind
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
class HistoryScrollStateUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun scrollPositionSurvivesConfigurationChange() {
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent {
            DdiaryTheme(darkTheme = false) {
                historyScreen(
                    state = longState(),
                    actions = HistoryActions(onRetryLoad = {}, onLoadEarlier = {}, onSearchQueryChanged = {}),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Record 30"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Record 30").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Record 30").assertIsDisplayed()
    }

    @Test
    fun scrollPositionSurvivesSwitchingBottomBarDestinations() {
        var showHistory by mutableStateOf(true)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val holder = rememberSaveableStateHolder()
                if (showHistory) {
                    holder.SaveableStateProvider("history") {
                        historyScreen(
                            state = longState(),
                            actions = HistoryActions(onRetryLoad = {}, onLoadEarlier = {}, onSearchQueryChanged = {}),
                            contentPadding = PaddingValues(),
                        )
                    }
                } else {
                    Text("Home")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Record 30"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Record 30").assertIsDisplayed()

        composeRule.runOnUiThread { showHistory = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.runOnUiThread { showHistory = true }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Record 30").assertIsDisplayed()
    }

    private fun longState(): HistoryUiState = HistoryUiState(
        isLoading = false,
        days = listOf(
            HistoryDayUi(
                localEpochDay = 20_804,
                title = HistoryDayTitle.Today,
                rows = (1..40).map { index ->
                    HistoryRowUi(
                        id = "row-$index",
                        kind = TimelineRecordKind.GLUCOSE,
                        title = "Record $index",
                        subtitle = "Fingerstick",
                        eventTimeText = "10:00",
                    )
                },
            ),
        ),
        hasMore = false,
        isLoadingEarlier = false,
        loadError = false,
    )
}
