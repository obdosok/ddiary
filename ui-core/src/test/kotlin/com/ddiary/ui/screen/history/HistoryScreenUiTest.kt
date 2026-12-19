package com.ddiary.ui.screen.history

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.screen.composer.createComposerViewModel
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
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
class HistoryScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsTitleDayHeadingsAndMergedInsulinAndGlucoseRows() {
        showHistory(sampleState())

        composeRule.onNodeWithText("History")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithText("Today")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithText("Yesterday")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        composeRule.onNodeWithText("12 December")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        val insulin = composeRule.onNode(
            hasText("4 U bolus") and
                hasText("Fiasp · Abdomen, left · NFC pen · air shot") and
                hasText("13:20"),
        )
        insulin.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        assertEquals(
            false,
            insulin.fetchSemanticsNode().config.contains(SemanticsActions.OnClick),
        )

        composeRule.onNode(
            hasText("124 mg/dL") and hasText("Fingerstick") and hasText("09:10"),
        ).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Outside usual range").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("This reading is outside the usual range.")
            .assertIsDisplayed()
        composeRule.onNode(hasText("14 U basal") and hasText("Lantus · site not set") and hasText("20:00"))
            .assertIsDisplayed()
    }

    @Test
    fun emptyDiaryShowsTheEmptyState() {
        showHistory(
            HistoryUiState(
                isLoading = false,
                days = emptyList(),
                hasMore = false,
                isLoadingEarlier = false,
                loadError = false,
            ),
        )

        composeRule.onNodeWithText("No records yet. Tap ＋ to add the first one.").assertIsDisplayed()
        composeRule.onNodeWithText("History").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Search history").assertDoesNotExist()
    }

    @Test
    fun firstPageLoadingShowsProgressInsteadOfTheEmptyState() {
        showHistory(
            HistoryUiState(
                isLoading = true,
                days = emptyList(),
                hasMore = false,
                isLoadingEarlier = false,
                loadError = false,
            ),
        )

        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        composeRule.onNodeWithText("No records yet. Tap ＋ to add the first one.").assertDoesNotExist()
        composeRule.onNodeWithText("Couldn't load the history.").assertDoesNotExist()
    }

    @Test
    fun loadErrorShowsBannerWithRetryAndKeepsShownRows() {
        var retries = 0
        showHistory(
            sampleState(loadError = true),
            onRetryLoad = { retries += 1 },
        )

        composeRule.onNodeWithText("Couldn't load the history.").assertIsDisplayed()
        composeRule.onNodeWithText("4 U bolus").assertIsDisplayed()
        composeRule.onNodeWithText("Try again")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retries)
    }

    @Test
    fun earlierDaysIndicatorAtTheEndRequestsTheNextPage() {
        var loads = 0
        showHistory(
            longState(hasMore = true, isLoadingEarlier = false),
            onLoadEarlier = { loads += 1 },
        )

        assertEquals(0, loads)
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertDoesNotExist()

        composeRule.onNode(hasScrollAction()).performScrollToIndex(41)
        composeRule.waitForIdle()

        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertIsDisplayed()
        composeRule.waitForIdle()
        assertEquals(1, loads)
    }

    @Test
    fun aClickableHistoryRowHasTheEditActionLabel() {
        showHistory(sampleState(), onRecordClick = {})
        val row = composeRule.onNode(
            hasText("4 U bolus") and
                hasText("Fiasp · Abdomen, left · NFC pen · air shot") and
                hasText("13:20"),
        )
        assertEquals(
            "Edit",
            row.fetchSemanticsNode().config[SemanticsActions.OnClick].label,
        )
    }

    @Test
    fun aHistoryRowOpensTheEditor() {
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                GlucoseReading(
                    id = "glucose",
                    value = GlucoseValue.fromMgDl(124.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(1_800_000_000_000L, 0),
                    source = SourceId.MANUAL,
                    externalId = null,
                    updatedAtMs = 0,
                ),
            ),
        )
        val viewModel = createComposerViewModel(clock = FakeClock(1_800_000_000_000L), repository = repository)
        showHistory(sampleState(), onRecordClick = viewModel::onEditOpened, composer = viewModel)

        composeRule.onNodeWithText("124 mg/dL").performClick()
        composeRule.waitUntil(5_000L) { viewModel.state.value.isOpen }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Edit").assertIsDisplayed()
    }

    @Test
    fun mealRowShowsCarbsAndHasNoEditAction() {
        var clicks = 0
        showHistory(
            stateWithRows(
                HistoryRowUi(
                    id = "meal",
                    kind = TimelineRecordKind.MEAL,
                    title = "41 g carbs",
                    subtitle = "beet soup · Companion",
                    eventTimeText = "12:30",
                    editable = false,
                ),
            ),
            onRecordClick = { clicks += 1 },
        )

        val row = composeRule.onNode(
            hasText("41 g carbs") and hasText("beet soup · Companion") and hasText("12:30"),
        )
        row.assertIsDisplayed()
        assertEquals(
            false,
            row.fetchSemanticsNode().config.contains(SemanticsActions.OnClick),
        )
        row.performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun aMealRowShowsItsCoverPhotoThumbnail() {
        showHistory(
            stateWithRows(
                HistoryRowUi(
                    id = "meal",
                    kind = TimelineRecordKind.MEAL,
                    title = "41 g carbs",
                    subtitle = "beet soup",
                    eventTimeText = "12:30",
                    photoRef = com.ddiary.ui.screen.composer.photoRef(1),
                ),
                HistoryRowUi(
                    id = "plain",
                    kind = TimelineRecordKind.MEAL,
                    title = "20 g carbs",
                    subtitle = "toast",
                    eventTimeText = "12:40",
                ),
            ),
        )

        composeRule.onAllNodesWithContentDescription("Meal photo").assertCountEquals(1)
    }

    @Test
    fun importedMealRowIsTappableAndHasTheEditAction() {
        var clickedId: String? = null
        showHistory(
            stateWithRows(
                HistoryRowUi(
                    id = "meal",
                    kind = TimelineRecordKind.MEAL,
                    title = "41 g carbs",
                    subtitle = "beet soup · Companion",
                    eventTimeText = "12:30",
                ),
            ),
            onRecordClick = { clickedId = it },
        )

        composeRule.onNode(hasText("41 g carbs") and hasText("beet soup · Companion")).performClick()

        assertEquals("meal", clickedId)
    }

    @Test
    fun mealRowWithoutCarbsReadsCarbsNotSet() {
        showHistory(
            stateWithRows(
                HistoryRowUi(
                    id = "meal",
                    kind = TimelineRecordKind.MEAL,
                    title = "Carbs not set",
                    subtitle = "mystery dish · Companion",
                    eventTimeText = "12:30",
                    editable = false,
                ),
            ),
        )

        composeRule.onNode(
            hasText("Carbs not set") and hasText("mystery dish · Companion") and hasText("12:30"),
        ).assertIsDisplayed()
        composeRule.onNodeWithText("0 g carbs").assertDoesNotExist()
    }

    @Test
    fun importedInsulinRowShowsCompanionSourceAndHasTheEditAction() {
        var clickedId: String? = null
        showHistory(
            stateWithRows(
                HistoryRowUi(
                    id = "imported-insulin",
                    kind = TimelineRecordKind.INSULIN_BOLUS,
                    title = "4 U bolus",
                    subtitle = "Fiasp · site not set · Companion",
                    eventTimeText = "13:20",
                ),
            ),
            onRecordClick = { clickedId = it },
        )

        val row = composeRule.onNode(
            hasText("4 U bolus") and hasText("Fiasp · site not set · Companion") and hasText("13:20"),
        )
        row.assertIsDisplayed()
        assertEquals("Edit", row.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        row.performClick()
        assertEquals("imported-insulin", clickedId)
    }

    private fun stateWithRows(vararg rows: HistoryRowUi): HistoryUiState = HistoryUiState(
        isLoading = false,
        days = listOf(
            HistoryDayUi(
                localEpochDay = 20_804,
                title = HistoryDayTitle.Today,
                rows = rows.toList(),
            ),
        ),
        hasMore = false,
        isLoadingEarlier = false,
        loadError = false,
    )

    private fun longState(
        hasMore: Boolean,
        isLoadingEarlier: Boolean,
    ): HistoryUiState = HistoryUiState(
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
        hasMore = hasMore,
        isLoadingEarlier = isLoadingEarlier,
        loadError = false,
    )

    private fun sampleState(
        loadError: Boolean = false,
        hasMore: Boolean = false,
        isLoadingEarlier: Boolean = false,
    ): HistoryUiState = HistoryUiState(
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
                        isOutOfRange = false,
                    ),
                    HistoryRowUi(
                        id = "glucose",
                        kind = TimelineRecordKind.GLUCOSE,
                        title = "124 mg/dL",
                        subtitle = "Fingerstick",
                        eventTimeText = "09:10",
                        isOutOfRange = true,
                    ),
                ),
            ),
            HistoryDayUi(
                localEpochDay = 20_803,
                title = HistoryDayTitle.Yesterday,
                rows = listOf(
                    HistoryRowUi(
                        id = "basal",
                        kind = TimelineRecordKind.INSULIN_BASAL,
                        title = "14 U basal",
                        subtitle = "Lantus · site not set",
                        eventTimeText = "20:00",
                        isOutOfRange = false,
                    ),
                ),
            ),
            HistoryDayUi(
                localEpochDay = 20_802,
                title = HistoryDayTitle.Date("12 December"),
                rows = listOf(
                    HistoryRowUi(
                        id = "older",
                        kind = TimelineRecordKind.GLUCOSE,
                        title = "100 mg/dL",
                        subtitle = "Fingerstick",
                        eventTimeText = "08:00",
                        isOutOfRange = false,
                    ),
                ),
            ),
        ),
        hasMore = hasMore,
        isLoadingEarlier = isLoadingEarlier,
        loadError = loadError,
    )

    private fun showHistory(
        state: HistoryUiState,
        onRetryLoad: () -> Unit = {},
        onLoadEarlier: () -> Unit = {},
        onRecordClick: ((String) -> Unit)? = null,
        composer: ComposerViewModel? = null,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                historyScreen(
                    state = state,
                    actions = HistoryActions(
                        onRetryLoad = onRetryLoad,
                        onLoadEarlier = onLoadEarlier,
                        onSearchQueryChanged = {},
                    ),
                    contentPadding = PaddingValues(),
                    onRecordClick = onRecordClick,
                )
                if (composer != null) {
                    val composerState by composer.state.collectAsState()
                    if (composerState.isOpen) composerSheet(composer)
                }
            }
        }
        composeRule.waitForIdle()
    }
}
