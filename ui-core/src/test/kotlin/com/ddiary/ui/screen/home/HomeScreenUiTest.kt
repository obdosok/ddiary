package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class HomeScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun noReadingShowsPlaceholdersTheEmptyRecordsTextAndNoHistoryButton() {
        showHome(HomeUiState(isLoading = false, latestReading = null, latestRecords = emptyList(), loadError = false))
        composeRule.onNodeWithText("—").assertIsDisplayed()
        composeRule.onNodeWithText("No readings yet").assertIsDisplayed()
        composeRule.onNodeWithText("No records yet. Tap ＋ to add the first one.").assertIsDisplayed()
        composeRule.onNodeWithText("Full history").assertDoesNotExist()
    }

    @Test
    fun readingHeaderShowsValueUnitAgeAndTheNeutralOutOfRangeMarker() {
        showHome(
            HomeUiState(
                isLoading = false,
                latestReading = HomeHeaderReading(
                    valueText = "124",
                    unitText = "mg/dL",
                    age = HomeAge.Minutes(25),
                    isOutOfRange = true,
                ),
                latestRecords = emptyList(),
                loadError = false,
            ),
        )
        composeRule.onNode(hasText("124") and hasText("mg/dL") and hasText("fingerstick · 25 min ago"))
            .assertIsDisplayed()
        composeRule.onNodeWithText("Outside usual range").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("This reading is outside the usual range.").assertIsDisplayed()
    }

    @Test
    fun ageHoursAndMinutesAreFormattedFromTheStructuredAge() {
        showHome(
            HomeUiState(
                isLoading = false,
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.HoursMinutes(2, 5), false),
                latestRecords = emptyList(),
                loadError = false,
            ),
        )
        composeRule.onNodeWithText("fingerstick · 2 h 5 min ago").assertIsDisplayed()
    }

    @Test
    fun wholeHoursUseTheHoursOnlyAgeString() {
        showHome(
            HomeUiState(
                isLoading = false,
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Hours(2), false),
                latestRecords = emptyList(),
                loadError = false,
            ),
        )
        composeRule.onNodeWithText("fingerstick · 2 h ago").assertIsDisplayed()
    }

    @Test
    fun latestRecordsShowRowsAndFullHistoryNavigates() {
        var historyClicks = 0
        showHome(
            HomeUiState(
                isLoading = false,
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
                latestRecords = listOf(
                    HomeRecordRow("a", "124", "mg/dL", "14:30", false),
                    HomeRecordRow("b", "5.9", "mmol/L", "13:10", true),
                    HomeRecordRow("c", "100", "mg/dL", "12:00", false),
                ),
                loadError = false,
            ),
            onFullHistoryClick = { historyClicks += 1 },
        )
        composeRule.onNode(hasText("124") and hasText("14:30")).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNode(hasText("5.9") and hasText("13:10")).assertIsDisplayed()
        composeRule.onNode(hasText("100") and hasText("12:00")).assertIsDisplayed()
        composeRule.onNodeWithText("Full history")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, historyClicks)
    }

    @Test
    fun loadErrorShowsTheBannerAndTryAgainWithATouchTarget() {
        var retries = 0
        showHome(
            HomeUiState(isLoading = false, latestReading = null, latestRecords = emptyList(), loadError = true),
            onRetryLoad = { retries += 1 },
        )
        composeRule.onNodeWithText("Couldn't load the diary.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retries)
    }

    @Test
    fun homeContentStaysInsideTheStatusAndNavigationBarPadding() {
        val topInset = 24.dp
        val bottomInset = 80.dp
        val screenWidth = 320.dp
        val screenHeight = 640.dp
        composeRule.setContent {
            Box(modifier = Modifier.size(screenWidth, screenHeight)) {
                DdiaryTheme(darkTheme = false) {
                    homeScreen(
                        state = HomeUiState(
                            isLoading = false,
                            latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
                            latestRecords = listOf(HomeRecordRow("a", "100", "mg/dL", "14:30", false)),
                            loadError = false,
                        ),
                        actions = HomeActions(onRetryLoad = {}, onFullHistoryClick = {}, onMinuteTick = {}),
                        contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        with(composeRule.density) {
            val headerTop = composeRule.onNodeWithText("124").fetchSemanticsNode().boundsInRoot.top
            val buttonBottom = composeRule.onNodeWithText("Full history").fetchSemanticsNode().boundsInRoot.bottom
            assertTrue(headerTop >= topInset.toPx(), "header top $headerTop should clear $topInset")
            assertTrue(
                buttonBottom <= screenHeight.toPx() - bottomInset.toPx(),
                "button bottom $buttonBottom should clear the bottom inset",
            )
        }
    }

    private fun showHome(
        state: HomeUiState,
        onRetryLoad: () -> Unit = {},
        onFullHistoryClick: () -> Unit = {},
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state,
                    actions = HomeActions(
                        onRetryLoad = onRetryLoad,
                        onFullHistoryClick = onFullHistoryClick,
                        onMinuteTick = {},
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
    }
}
