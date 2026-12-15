package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.ddiary.ui.component.TimelineRecordKind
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
class HistorySearchUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun typingFiltersResultsAndClearingRestoresTheFullList() {
        showSearchHistory(sampleState())
        val field = composeRule.onNodeWithContentDescription("Search history")
        composeRule.onNodeWithText("Search: “basal”, “Fiasp”").assertIsDisplayed()

        field.performTextInput("fiasp")
        composeRule.waitForIdle()

        field.assertTextContains("fiasp")
        composeRule.onNodeWithText("4 U bolus").assertIsDisplayed()
        composeRule.onNodeWithText("124\u00A0mg/dL").assertDoesNotExist()

        field.performTextClearance()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("4 U bolus").assertIsDisplayed()
        composeRule.onNodeWithText("124\u00A0mg/dL").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianHintUsesTheCatalogNameFiasp() {
        showSearchHistory(sampleState())

        composeRule.onNodeWithText("Поиск: «базал», «Fiasp»").assertIsDisplayed()
    }

    @Test
    fun noResultsShowsMessageWithQueryAndKeepsFieldText() {
        showSearchHistory(
            HistoryUiState(isLoading = false, days = emptyList(), searchQuery = "paste"),
        )

        composeRule.onNodeWithText("Nothing found for “paste”")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeRule.onNodeWithContentDescription("Search history").assertTextContains("paste")
    }

    @Test
    fun searchResultRowOpensTheRecordCallback() {
        var clickedId: String? = null
        showSearchHistory(
            sampleState().copy(searchQuery = "fiasp"),
            onRecordClick = { clickedId = it },
        )

        composeRule.onNode(
            hasText("4 U bolus") and hasText("Fiasp · Abdomen, left · NFC pen · air shot") and hasText("13:20"),
        ).performClick()

        assertEquals("bolus", clickedId)
    }

    private fun sampleState(): HistoryUiState = HistoryUiState(
        isLoading = false,
        days = listOf(
            HistoryDayUi(
                localEpochDay = 20_804,
                title = HistoryDayTitle.Today,
                rows = listOf(
                    HistoryRowUi(
                        id = "bolus",
                        kind = TimelineRecordKind.INSULIN_BOLUS,
                        title = "4 U bolus",
                        subtitle = "Fiasp · Abdomen, left · NFC pen · air shot",
                        eventTimeText = "13:20",
                    ),
                    HistoryRowUi(
                        id = "glucose",
                        kind = TimelineRecordKind.GLUCOSE,
                        title = "124\u00A0mg/dL",
                        subtitle = "Fingerstick",
                        eventTimeText = "09:10",
                    ),
                ),
            ),
        ),
    )

    private fun showSearchHistory(
        initialState: HistoryUiState,
        onRecordClick: ((String) -> Unit)? = null,
    ) {
        val allDays = initialState.days
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                var state by remember { mutableStateOf(initialState) }
                historyScreen(
                    state = state,
                    actions = HistoryActions(
                        onRetryLoad = {},
                        onLoadEarlier = {},
                        onSearchQueryChanged = { query ->
                            val days = if (query.isBlank()) {
                                allDays
                            } else {
                                allDays.mapNotNull { day ->
                                    day.rows.filter {
                                        it.title.contains(query, ignoreCase = true) ||
                                            it.subtitle.contains(query, ignoreCase = true)
                                    }.takeIf { it.isNotEmpty() }?.let { day.copy(rows = it) }
                                }
                            }
                            state = state.copy(searchQuery = query, days = days)
                        },
                    ),
                    contentPadding = PaddingValues(),
                    onRecordClick = onRecordClick,
                )
            }
        }
        composeRule.waitForIdle()
    }
}
