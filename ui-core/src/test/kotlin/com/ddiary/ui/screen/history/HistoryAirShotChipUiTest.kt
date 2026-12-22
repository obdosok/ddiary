package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class HistoryAirShotChipUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: HistoryUiState, onChanged: (Boolean) -> Unit = {}) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                historyScreen(
                    state = state,
                    actions = HistoryActions(
                        onRetryLoad = {},
                        onLoadEarlier = {},
                        onSearchQueryChanged = {},
                        onShowAirShotsChanged = onChanged,
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
    }

    private val day = HistoryDayUi(
        localEpochDay = 1,
        title = HistoryDayTitle.Today,
        rows = listOf(
            HistoryRowUi(
                id = "g",
                kind = com.ddiary.ui.component.TimelineRecordKind.GLUCOSE,
                title = "124 mg/dL",
                subtitle = "Fingerstick",
                eventTimeText = "09:10",
            ),
        ),
    )

    @Test
    fun theChipIsAbsentWithoutAirShots() {
        show(HistoryUiState(isLoading = false, days = listOf(day), hasAirShots = false))
        composeRule.onNodeWithText("Show air shots").assertDoesNotExist()
    }

    @Test
    fun tappingTheChipReportsTheOppositeChoice() {
        val seen = mutableListOf<Boolean>()
        show(HistoryUiState(isLoading = false, days = listOf(day), hasAirShots = true)) { seen += it }
        composeRule.onNodeWithText("Show air shots").assertIsDisplayed().performClick()
        assertEquals(listOf(true), seen)
    }
}
