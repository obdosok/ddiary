package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.chart.ChartActivityData
import com.ddiary.ui.chart.ChartActivitySample
import com.ddiary.ui.chart.ChartActivitySession
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartNavigationCallbacks
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.chart.chartGutters
import com.ddiary.ui.chart.chartXFor
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartUiState
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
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
    fun noReadingShowsPlaceholdersTheEmptyTilesAndTheChartCard() {
        showHome(emptyState())
        composeRule.onNode(hasText("—") and hasText("No readings yet")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Insulin, no bolus doses yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(LAST_24H_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("Last 24 h", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("0 U", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("bolus", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Full history").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            "Overview of 3 days. Tap or drag the frame to move there.",
        ).assertIsDisplayed()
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
                    carbsLast24hText = "150",
                ),
            ),
        )
        val insulin = composeRule.onNodeWithContentDescription("Insulin, 4 units, 22 minutes ago")
        val last24h = composeRule.onNodeWithContentDescription(
            "Last 24 hours, 18 units of bolus insulin, 150 grams of carbs",
        )
        insulin.assertIsDisplayed()
        last24h.assertIsDisplayed()
        composeRule.onNodeWithText("4 U", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("22 min", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("18 U", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("150 g", useUnmergedTree = true).assertIsDisplayed()
        val insulinBounds = insulin.fetchSemanticsNode().boundsInRoot
        val last24hBounds = last24h.fetchSemanticsNode().boundsInRoot
        assertTrue(insulinBounds.left < last24hBounds.left, "Insulin tile must come before Last 24 h")
    }

    @Test
    fun mealTileSitsBetweenInsulinAndLast24hWithCarbsAgeAndSpokenCopy() {
        showHome(emptyState().copy(tiles = tilesWithMeal(HomeMealTileUi("meal", "45", HomeAge.HoursMinutes(1, 10)))))
        val insulin = composeRule.onNodeWithContentDescription("Insulin, no bolus doses yet").fetchSemanticsNode()
        val meal = composeRule.onNodeWithContentDescription("Meal, 45 grams of carbs, 1 hour 10 minutes ago")
        meal.assertIsDisplayed()
        composeRule.onNodeWithText("45 g", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 h 10 m", useUnmergedTree = true).assertIsDisplayed()
        val last24h = composeRule.onNodeWithContentDescription(LAST_24H_EMPTY)
            .fetchSemanticsNode()
        val mealBounds = meal.fetchSemanticsNode().boundsInRoot
        assertTrue(insulin.boundsInRoot.left < mealBounds.left, "Meal tile must come after Insulin")
        assertTrue(mealBounds.left < last24h.boundsInRoot.left, "Meal tile must come before Last 24 h")
    }

    @Test
    fun importedMealWithoutCarbsShowsCarbsNotSetAndNeverZeroGrams() {
        showHome(
            emptyState().copy(
                tiles = tilesWithMeal(HomeMealTileUi("imported", null, HomeAge.Minutes(5)))
                    .copy(carbsLast24hText = "150"),
            ),
        )
        composeRule.onNodeWithText("Carbs not set", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("5 min", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("0 g", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun noMealShowsDashWithoutAgeLineAndSpokenNoMealCopy() {
        showHome(emptyState())
        composeRule.onNodeWithContentDescription("Meal, no meals yet").assertIsDisplayed()
        composeRule.onAllNodesWithText("min", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun tappingTheMealTileOpensThatMealById() {
        val opened = mutableListOf<String>()
        showHome(
            emptyState().copy(tiles = tilesWithMeal(HomeMealTileUi("meal-7", "45", HomeAge.Minutes(20)))),
            actions = HomeActions(onRetryLoad = {}, onRecordClick = { opened += it }),
        )
        composeRule.onNodeWithContentDescription("Meal, 45 grams of carbs, 20 minutes ago").performClick()
        assertEquals(listOf("meal-7"), opened)
    }

    @Test
    @Config(fontScale = 1.5f)
    fun allTilesStayDisplayedAtLargeFontScale() {
        showHome(
            emptyState().copy(tiles = tilesWithMeal(HomeMealTileUi("meal", "45", HomeAge.Minutes(20)))),
            slots = ChartSlots(extraTiles = { Text("TIR 72%") }),
        )
        composeRule.onNodeWithContentDescription("Insulin, no bolus doses yet").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Meal, 45 grams of carbs, 20 minutes ago").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(LAST_24H_EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText("TIR 72%").assertIsDisplayed()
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
        composeRule.onNodeWithContentDescription(
            "Last 24 hours, 1 unit of bolus insulin, 0 grams of carbs",
        ).assertIsDisplayed()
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
    fun readingHeaderShowsValueAgeAndTheNeutralOutOfRangeMarker() {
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
        composeRule.onNode(hasText("124") and hasText("25 min ago")).assertIsDisplayed()
        composeRule.onNodeWithText("mg/dL").assertDoesNotExist()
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
        composeRule.onNode(hasText("124") and hasText("2 h 5 min ago")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("fingerstick · 2 h 5 min ago").assertIsDisplayed()
    }

    @Test
    fun wholeHoursUseTheHoursOnlyAgeString() {
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Hours(2), false),
            ),
        )
        composeRule.onNode(hasText("124") and hasText("2 h ago")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("fingerstick · 2 h ago").assertIsDisplayed()
    }

    @Test
    fun homeChartCardShowsIconButtonsWithoutSpanChipsAndTheMinimap() {
        var fullscreenClicks = 0
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
            ),
            chart = sampleChart(onFullscreen = { fullscreenClicks += 1 }),
        )
        listOf("3 h", "6 h", "24 h", "3 d").forEach { label ->
            composeRule.onAllNodesWithText(label).assertCountEquals(0)
        }
        composeRule.onNodeWithContentDescription("Back to now").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Go to date").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Overview of 3 days. Tap or drag the frame to move there.",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Glucose chart, 6 h: latest 124, lowest 124, highest 124 mg/dL. " +
                "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0.",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Full screen")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, fullscreenClicks)
    }

    @Test
    fun homeChartMinimapDragCallsThePanNavigationCallback() {
        val panDeltas = mutableListOf<Long>()
        val base = sampleChart()
        val chart = base.copy(
            actions = base.actions.copy(
                navigation = ChartNavigationCallbacks(onPan = { panDeltas += it }),
            ),
        )
        showHome(emptyState(), chart = chart)
        val minimap = composeRule.onNodeWithContentDescription(
            "Overview of 3 days. Tap or drag the frame to move there.",
        )
        val width = minimap.fetchSemanticsNode().size.width.toFloat()
        minimap.performTouchInput {
            down(Offset(width * 0.96f, centerY))
            moveTo(Offset(width * 0.7f, centerY))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(panDeltas.isNotEmpty() && panDeltas.all { it < 0L })
    }

    @Test
    fun homeChartCardShowsTheSourcesActionWhenNoDataSourceExists() {
        var sourceClicks = 0
        showHome(
            emptyState(),
            chart = sampleChart(
                state = chartState(points = emptyList(), emptyState = ChartEmptyState.NO_DATA_SOURCE),
            ),
            actions = HomeActions(onRetryLoad = {}, onOpenSources = { sourceClicks += 1 }),
        )
        composeRule.onNodeWithText("Glucose readings appear here once a data source is connected.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Data sources")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, sourceClicks)
    }

    @Test
    fun homeChartHidesTheProgressBarDuringTheInitialLocalLoad() {
        showHome(
            emptyState(),
            chart = sampleChart(state = chartState().copy(isLoading = true)),
        )
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertDoesNotExist()
    }

    @Test
    fun homeChartShowsTheProgressBarWhileAnOlderDayLoads() {
        showHome(
            emptyState(),
            chart = sampleChart(state = chartState().copy(isLoading = true, isLoadingDay = true)),
        )
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertIsDisplayed()
    }

    @Test
    fun homeChartShowsTheDayLoadErrorAndRetryCallback() {
        var retries = 0
        showHome(
            emptyState(),
            chart = sampleChart(
                state = chartState().copy(loadError = true),
                onRetryLoad = { retries += 1 },
            ),
        )
        composeRule.onNodeWithText("Couldn't load this day.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(1, retries)
    }

    @Test
    fun homeRendersHeaderTrailingAndExtraTilesFromChartSlots() {
        showHome(
            emptyState().copy(
                latestReading = HomeHeaderReading("124", "mg/dL", HomeAge.Minutes(5), false),
            ),
            slots = ChartSlots(
                headerTrailing = { Text("In range") },
                headerMeta = { Text("app-computed trend") },
                extraTiles = { Text("TIR 72%") },
            ),
        )
        composeRule.onNodeWithText("In range").assertIsDisplayed()
        composeRule.onNodeWithText("app-computed trend").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Source and trend").performClick()
        composeRule.onNodeWithText("app-computed trend").assertIsDisplayed()
        val extraTile = composeRule.onNodeWithText("TIR 72%")
        extraTile.assertIsDisplayed()
        val last24h = composeRule.onNodeWithContentDescription(LAST_24H_EMPTY)
            .fetchSemanticsNode().boundsInRoot
        val extraTileBounds = extraTile.fetchSemanticsNode().boundsInRoot
        assertTrue(
            extraTileBounds.left >= last24h.right,
            "extraTiles must render in the same row as the stat tiles after Last 24 h",
        )
        assertTrue(
            extraTileBounds.top < last24h.bottom && extraTileBounds.bottom > last24h.top,
            "extraTiles must share the tiles row vertically",
        )
    }

    @Test
    fun homeChartDatePickerUsesTodayFromTheClockWhenItOpens() {
        var today = LocalDate.of(2026, 12, 15)
        var selected: LocalDate? = null
        val pickerVisible = mutableStateOf(false)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = emptyState(),
                    actions = HomeActions(onRetryLoad = {}),
                    chart = sampleChart(
                        state = chartState().copy(
                            navigation = ChartNavigationState(
                                loadedRange = ChartLoadedRange(CHART_NOW - 3 * DAY_MS, CHART_NOW),
                                datePickerVisible = pickerVisible.value,
                            ),
                        ),
                        today = { today },
                        onDateSelected = { selected = it },
                    ),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
        today = LocalDate.of(2026, 12, 16)
        pickerVisible.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OK").performClick()
        composeRule.waitForIdle()
        assertEquals(LocalDate.of(2026, 12, 16), selected)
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
                    lineText = "Tresiba · 14 U · in 25 min",
                ),
            ),
            actions = HomeActions(
                onRetryLoad = {},
                onBasalAddClick = { insulinId, dose ->
                    addedInsulinId = insulinId
                    addedDose = dose.units
                },
            ),
        )
        composeRule.onNodeWithText("Basal at 15:00").assertIsDisplayed()
        composeRule.onNodeWithText("Tresiba · 14 U · in 25 min").assertIsDisplayed()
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
        val tilesBottom = composeRule.onNodeWithContentDescription("Insulin, no bolus doses yet")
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
                    lineText = "Tresiba · 14 U · 10 min ago",
                ),
            ),
            actions = HomeActions(onRetryLoad = {}, onBasalAddClick = { _, _ -> addCalls += 1 }),
        )
        val card = composeRule.onNodeWithContentDescription(
            "Basal at 15:00, Tresiba, 14 units as scheduled, 10 minutes ago",
        )
        card.assertIsDisplayed()
        val customActions = card.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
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
            actions = HomeActions(onRetryLoad = { retries += 1 }),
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
                        ),
                        actions = HomeActions(onRetryLoad = {}),
                        chart = sampleChart(),
                        contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        with(composeRule.density) {
            val headerTop = composeRule.onNodeWithText("124").fetchSemanticsNode().boundsInRoot.top
            val minimapBottom = composeRule
                .onNodeWithContentDescription("Overview of 3 days. Tap or drag the frame to move there.")
                .fetchSemanticsNode().boundsInRoot.bottom
            assertTrue(headerTop >= topInset.toPx(), "header top $headerTop should clear $topInset")
            assertTrue(
                minimapBottom <= screenHeight.toPx() - bottomInset.toPx(),
                "chart bottom $minimapBottom should clear the bottom inset",
            )
        }
    }

    @Test
    fun theHomeChartCardDrawsTheActivityBandWhenTheChartHasActivity() {
        val samples = listOf(62.0, 141.0).mapIndexed { index, bpm ->
            ChartActivitySample(ActivityMetric.HEART_RATE, CHART_NOW - (index + 1) * 60_000L, bpm)
        }
        showHome(emptyState(), sampleChart(chartState(activity = ChartActivityData(samples = samples))))
        composeRule.onAllNodesWithContentDescription("Heart rate, 62 to 141 bpm", substring = true)
            .assertCountEquals(1)
    }

    @Test
    fun theHomeChartCardHasNoBandTextWithoutActivity() {
        showHome(emptyState())
        composeRule.onAllNodesWithContentDescription("bpm", substring = true).assertCountEquals(0)
    }

    @Test
    fun tappingASpanOnTheHomeChartOpensDetailsWithoutEditOrDelete() {
        val start = CHART_NOW - 3 * HOUR_MS
        val session = ChartActivitySession(
            id = "hc", startUtcMs = start, endUtcMs = start + HOUR_MS, type = ActivityType.RUNNING,
            intensity = null, source = SourceId.HEALTH_CONNECT,
        )
        val sample = ChartActivitySample(ActivityMetric.HEART_RATE, CHART_NOW - 60_000L, 90.0)
        showHome(
            emptyState(),
            sampleChart(chartState(activity = ChartActivityData(samples = listOf(sample), sessions = listOf(session)))),
        )
        val node = composeRule.onNodeWithContentDescription("Heart rate", substring = true).fetchSemanticsNode()
        val gutters = chartGutters(composeRule.density, bandPresent = true)
        val plotWidth = node.size.width - gutters.left - gutters.right
        val plotHeight = node.size.height - gutters.top - gutters.bottom
        val viewport = ChartViewport.endingAt(CHART_NOW, ChartSpan.SIX_HOURS)
        val x = gutters.left + plotWidth * chartXFor(start + HOUR_MS / 2, viewport, 1f)
        val y = gutters.top + plotHeight + with(composeRule.density) { 20.dp.toPx() }
        composeRule.onNodeWithContentDescription("Heart rate", substring = true).performTouchInput {
            down(Offset(x, y))
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Source: Health Connect").assertExists()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
    }

    private fun tilesWithMeal(meal: HomeMealTileUi): HomeTilesUi = emptyState().tiles.copy(meal = meal)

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
        loadError = false,
    )

    private fun showHome(
        state: HomeUiState,
        chart: HomeChart = sampleChart(),
        slots: ChartSlots = ChartSlots(),
        actions: HomeActions = HomeActions(onRetryLoad = {}),
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state,
                    actions = actions,
                    chart = chart,
                    contentPadding = PaddingValues(),
                    slots = slots,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun sampleChart(
        state: ChartUiState = chartState(),
        onFullscreen: () -> Unit = {},
        today: () -> LocalDate = { LocalDate.of(2026, 12, 15) },
        onDateSelected: (LocalDate) -> Unit = {},
        onRetryLoad: () -> Unit = {},
    ): HomeChart = HomeChart(
        state = state,
        actions = ChartScreenActions(
            onSpanSelected = {},
            onNow = {},
            onMinimapTap = {},
            onJumpToDate = {},
            onDatePickerDismissed = {},
            onDateSelected = onDateSelected,
            onRetryLoad = onRetryLoad,
        ),
        display = ChartDisplay(
            formatting = ChartFormatting(
                unit = DisplayUnit.MG_DL,
                formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L")),
                locale = Locale.ENGLISH,
            ),
            offsetSecondsAt = { 0 },
            today = today,
        ),
        onFullscreen = onFullscreen,
    )

    private fun chartState(
        points: List<ChartPoint> = listOf(
            ChartPoint.from(
                GlucoseReading(
                    id = "chart-reading",
                    value = GlucoseValue.fromMgDl(124.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(CHART_NOW - HOUR_MS, 0),
                    source = SourceId.LOCAL_COMPANION,
                    externalId = null,
                    updatedAtMs = 0L,
                ),
            ),
        ),
        emptyState: ChartEmptyState? = null,
        activity: ChartActivityData = ChartActivityData(),
    ): ChartUiState = ChartUiState(
        span = ChartSpan.SIX_HOURS,
        viewport = ChartViewport.endingAt(CHART_NOW, ChartSpan.SIX_HOURS),
        followingNow = true,
        displayUnit = DisplayUnit.MG_DL,
        points = points,
        emptyState = emptyState,
        activity = activity,
        isLoading = false,
        loadError = false,
        navigation = ChartNavigationState(
            loadedRange = ChartLoadedRange(CHART_NOW - 3 * DAY_MS, CHART_NOW),
        ),
    )

    private companion object {
        const val LAST_24H_EMPTY = "Last 24 hours, 0 units of bolus insulin, 0 grams of carbs"
        const val HOUR_MS = 60 * 60 * 1_000L
        const val DAY_MS = 24 * HOUR_MS
        val CHART_NOW: Long =
            LocalDateTime.of(2026, 12, 15, 16, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}
