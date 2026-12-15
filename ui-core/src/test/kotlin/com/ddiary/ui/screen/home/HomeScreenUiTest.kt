package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.screen.composer.ComposerViewModel
import com.ddiary.ui.screen.composer.composerSheet
import com.ddiary.ui.screen.composer.createComposerViewModel
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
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
    fun noReadingShowsPlaceholdersTheEmptyTilesTheEmptyRecordsTextAndNoHistoryButton() {
        showHome(emptyState())
        composeRule.onNode(hasText("—") and hasText("No readings yet")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Insulin, no doses yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Last 24 hours, 0 units of insulin").assertIsDisplayed()
        composeRule.onNodeWithText("Last 24 h", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("0 U", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("No records yet. Tap ＋ to add the first one.").assertIsDisplayed()
        composeRule.onNodeWithText("Full history").assertDoesNotExist()
    }

    @Test
    fun tilesShowLastDoseAgeAndTotalWithSpokenCopyInSpecOrder() {
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
                tiles = HomeTilesUi(
                    insulinDoseText = "4",
                    insulinAge = HomeAge.Minutes(22),
                    insulinLast24hText = "18",
                    insulinDosePluralCount = 4,
                    insulinLast24hPluralCount = 18,
                ),
            ),
        )
        val insulin = composeRule.onNodeWithContentDescription("Insulin, 4 units, 22 minutes ago")
        val last24h = composeRule.onNodeWithContentDescription("Last 24 hours, 18 units of insulin")
        insulin.assertIsDisplayed()
        last24h.assertIsDisplayed()
        composeRule.onNodeWithText("4 U", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("22 min", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("18 U", useUnmergedTree = true).assertIsDisplayed()
        val insulinBounds = insulin.fetchSemanticsNode().boundsInRoot
        val last24hBounds = last24h.fetchSemanticsNode().boundsInRoot
        assertTrue(insulinBounds.left < last24hBounds.left, "Insulin tile must come before Last 24 h")
    }

    @Test
    fun tileSpokenCopyUsesSingularUnitsAndMinutes() {
        showHome(
            emptyState().copy(
                tiles = HomeTilesUi(
                    insulinDoseText = "1",
                    insulinAge = HomeAge.Minutes(1),
                    insulinLast24hText = "1",
                    insulinDosePluralCount = 1,
                    insulinLast24hPluralCount = 1,
                ),
            ),
        )
        composeRule.onNodeWithContentDescription("Insulin, 1 unit, 1 minute ago").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Last 24 hours, 1 unit of insulin").assertIsDisplayed()
    }

    @Test
    fun tileSpokenCopyFormatsHoursMinutesAndFractionalDose() {
        showHome(
            emptyState().copy(
                tiles = HomeTilesUi(
                    insulinDoseText = "4.5",
                    insulinAge = HomeAge.HoursMinutes(2, 5),
                    insulinLast24hText = "18",
                    insulinDosePluralCount = 2,
                    insulinLast24hPluralCount = 18,
                ),
            ),
        )
        composeRule.onNodeWithContentDescription("Insulin, 4.5 units, 2 hours 5 minutes ago").assertIsDisplayed()
    }

    @Test
    fun readingHeaderShowsValueUnitAgeAndTheNeutralOutOfRangeMarker() {
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading(
                    valueText = "124",
                    unitText = "mg/dL",
                    age = HomeAge.Minutes(25),
                    isOutOfRange = true,
                ),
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
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.HoursMinutes(2, 5), false),
            ),
        )
        composeRule.onNodeWithText("fingerstick · 2 h 5 min ago").assertIsDisplayed()
    }

    @Test
    fun wholeHoursUseTheHoursOnlyAgeString() {
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Hours(2), false),
            ),
        )
        composeRule.onNodeWithText("fingerstick · 2 h ago").assertIsDisplayed()
    }

    @Test
    fun latestRecordsShowMixedGlucoseAndInsulinRowsAndFullHistoryNavigates() {
        var historyClicks = 0
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
                latestRecords = listOf(
                    HomeRecordRow("i", "4", "U", "14:30", false, TimelineRecordKind.INSULIN_BOLUS),
                    HomeRecordRow("a", "124", "mg/dL", "14:10", false),
                    HomeRecordRow("c", "12", "U", "13:40", false, TimelineRecordKind.INSULIN_BASAL),
                    HomeRecordRow("b", "5.9", "mmol/L", "13:10", true),
                ),
            ),
            onFullHistoryClick = { historyClicks += 1 },
        )
        composeRule.onNode(hasText("4") and hasText("U") and hasText("14:30"))
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNode(hasText("124") and hasText("14:10")).assertIsDisplayed()
        composeRule.onNode(hasText("12") and hasText("U") and hasText("13:40")).assertIsDisplayed()
        composeRule.onNode(hasText("5.9") and hasText("13:10")).assertIsDisplayed()
        composeRule.onNodeWithText("Full history")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, historyClicks)
    }

    @Test
    fun aClickableLatestRecordRowHasTheEditActionLabel() {
        showHome(
            emptyState().copy(
                latestRecords = listOf(HomeRecordRow("a", "124", "mg/dL", "14:10", false)),
            ),
            onRecordClick = {},
        )
        val row = composeRule.onNode(hasText("124") and hasText("14:10"))
        assertEquals(
            "Edit",
            row.fetchSemanticsNode().config[SemanticsActions.OnClick].label,
        )
    }

    @Test
    fun aLatestRecordRowOpensTheEditorWithThatRecordId() {
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                GlucoseReading(
                    id = "home-glucose",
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
        showHomeWithComposer(
            state = emptyState().copy(
                latestRecords = listOf(HomeRecordRow("home-glucose", "124", "mg/dL", "14:10", false)),
            ),
            composer = viewModel,
        )

        composeRule.onNode(hasText("124") and hasText("14:10")).performClick()
        composeRule.waitUntil(5_000L) { viewModel.state.value.isOpen }
        composeRule.waitForIdle()

        assertEquals("home-glucose", viewModel.state.value.editingRecordId)
        composeRule.onNodeWithText("Edit").assertIsDisplayed()
    }

    @Test
    fun basalCardShowsTitleLineAndAddButtonAfterTheTiles() {
        var addedInsulinId: String? = null
        var addedDose: Double? = null
        showHome(
            emptyState().copy(
                basalReminder = BasalReminderUi(
                    insulinId = "tresiba",
                    standardDose = InsulinUnits(14.0),
                    insulinName = "Tresiba",
                    doseText = "14",
                    dosePluralCount = 14,
                    age = HomeAge.Minutes(25),
                    isOverdue = false,
                    titleText = "Basal at 15:00",
                    lineText = "Tresiba · 14 U as scheduled · in 25 min",
                ),
            ),
            onBasalAddClick = { insulinId, dose ->
                addedInsulinId = insulinId
                addedDose = dose.units
            },
        )
        composeRule.onNodeWithText("Basal at 15:00").assertIsDisplayed()
        composeRule.onNodeWithText("Tresiba · 14 U as scheduled · in 25 min").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Basal at 15:00, Tresiba, 14 units as scheduled, in 25 minutes",
        ).assertIsDisplayed()
        val add = composeRule.onNodeWithText("Add")
        add.assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals("tresiba", addedInsulinId)
        assertEquals(14.0, addedDose)

        val cardTop = composeRule.onNodeWithText("Basal at 15:00", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        val tilesBottom = composeRule.onNodeWithContentDescription("Insulin, no doses yet")
            .fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(cardTop >= tilesBottom, "the basal card must sit after the stat tiles")
    }

    @Test
    fun basalCardIsOneMergedNodeWithTheAddBasalDoseCustomAction() {
        var addCalls = 0
        showHome(
            emptyState().copy(
                basalReminder = BasalReminderUi(
                    insulinId = "tresiba",
                    standardDose = InsulinUnits(14.0),
                    insulinName = "Tresiba",
                    doseText = "14",
                    dosePluralCount = 14,
                    age = HomeAge.Minutes(10),
                    isOverdue = true,
                    titleText = "Basal at 15:00",
                    lineText = "Tresiba · 14 U as scheduled · 10 min ago",
                ),
            ),
            onBasalAddClick = { _, _ -> addCalls += 1 },
        )
        val card = composeRule.onNodeWithContentDescription(
            "Basal at 15:00, Tresiba, 14 units as scheduled, 10 minutes ago",
        )
        card.assertIsDisplayed()
        val customActions = card.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val addAction = customActions.single { it.label == "Add basal dose" }
        assertTrue(addAction.action())
        assertEquals(1, addCalls)
    }

    @Test
    fun basalCardIsAbsentWhenThereIsNoReminder() {
        showHome(emptyState())
        composeRule.onNodeWithText("Basal at 15:00").assertDoesNotExist()
        composeRule.onNodeWithText("Add").assertDoesNotExist()
    }

    @Test
    fun loadErrorShowsTheBannerAndTryAgainWithATouchTarget() {
        var retries = 0
        showHome(
            emptyState().copy(loadError = true),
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
                        state = emptyState().copy(
                            latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
                            latestRecords = listOf(HomeRecordRow("a", "100", "mg/dL", "14:30", false)),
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

    private fun emptyState(): HomeUiState = HomeUiState(
        isLoading = false,
        latestReading = null,
        tiles = HomeTilesUi(
            insulinDoseText = null,
            insulinAge = null,
            insulinLast24hText = "0",
            insulinDosePluralCount = null,
            insulinLast24hPluralCount = 0,
        ),
        basalReminder = null,
        latestRecords = emptyList(),
        loadError = false,
    )

    private fun showHome(
        state: HomeUiState,
        onRetryLoad: () -> Unit = {},
        onFullHistoryClick: () -> Unit = {},
        onBasalAddClick: (String, InsulinUnits) -> Unit = { _, _ -> },
        onRecordClick: ((String) -> Unit)? = null,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state,
                    actions = HomeActions(
                        onRetryLoad = onRetryLoad,
                        onFullHistoryClick = onFullHistoryClick,
                        onMinuteTick = {},
                        onBasalAddClick = onBasalAddClick,
                        onRecordClick = onRecordClick,
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun showHomeWithComposer(state: HomeUiState, composer: ComposerViewModel) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state,
                    actions = HomeActions(
                        onRetryLoad = {},
                        onFullHistoryClick = {},
                        onMinuteTick = {},
                        onRecordClick = composer::onEditOpened,
                    ),
                    contentPadding = PaddingValues(),
                )
                val composerState by composer.state.collectAsState()
                if (composerState.isOpen) composerSheet(composer)
            }
        }
        composeRule.waitForIdle()
    }
}
