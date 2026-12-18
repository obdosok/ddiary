package com.ddiary.ui.screen.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartEvent
import com.ddiary.ui.chart.ChartEventKind
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartNavigationCallbacks
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartOpenCallbacks
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartRangeBarActions
import com.ddiary.ui.chart.ChartRecordKind
import com.ddiary.ui.chart.ChartRecordRef
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.chart.chartIsDateSelectable
import com.ddiary.ui.chart.chartLocalDateToUtcDateMillis
import com.ddiary.ui.chart.chartRangeBar
import com.ddiary.ui.extension.ChartBackgroundLayer
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartNavigationUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun rangeBarShowsJumpToDateAndFullscreenIconButtonsWith48DpTargets() {
        var jumpClicks = 0
        var fullscreenClicks = 0
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                chartRangeBar(
                    selectedSpan = ChartSpan.SIX_HOURS,
                    actions = ChartRangeBarActions(
                        onSpanSelected = {},
                        onNow = {},
                        onJumpToDate = { jumpClicks += 1 },
                        onFullscreen = { fullscreenClicks += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Go to date")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithContentDescription("Full screen")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, jumpClicks)
        assertEquals(1, fullscreenClicks)
    }

    @Test
    fun fullscreenChartKeepsTheSpanChipsWithSixHoursSelected() {
        val now = utc(2026, 12, 15, 16, 0)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = chartState(now, datePickerVisible = false),
                    actions = actions(),
                    display = display(LocalDate.of(2026, 12, 15)),
                )
            }
        }
        composeRule.waitForIdle()
        listOf("3 h", "24 h", "3 d").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed().assertIsNotSelected()
        }
        composeRule.onNodeWithText("6 h").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithContentDescription("Back to now").assertIsDisplayed()
    }

    @Test
    fun fullscreenChartScreenOpensTheDatePickerAndConfirmsToday() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        var selected: LocalDate? = null
        var jumpClicks = 0
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = chartState(now, datePickerVisible = true),
                    actions = actions(
                        onJumpToDate = { jumpClicks += 1 },
                        onDateSelected = { selected = it },
                    ),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OK").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(today, selected)

        composeRule.onNodeWithContentDescription("Go to date").performClick()
        composeRule.waitForIdle()
        assertEquals(1, jumpClicks)
    }

    @Test
    fun fullscreenChartScreenCancelKeepsTheWindowAndOnlyTodayOrEarlierIsSelectable() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        var dismissed = false
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = chartState(now, datePickerVisible = true),
                    actions = actions(onDatePickerDismissed = { dismissed = true }),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)

        val todayMillis = chartLocalDateToUtcDateMillis(today)
        assertTrue(chartIsDateSelectable(todayMillis, todayMillis))
        assertFalse(chartIsDateSelectable(chartLocalDateToUtcDateMillis(today.plusDays(1)), todayMillis))
    }

    @Test
    fun fullscreenChartScreenShowsTheDayLoadErrorAndRetryKeepsTheChart() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        val reading = reading("a", now - HOUR_MS, 124.0)
        var retries = 0
        val state = chartState(now, datePickerVisible = false).copy(
            points = listOf(ChartPoint.from(reading)),
            emptyState = null,
            loadError = true,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = actions(onRetryLoad = { retries += 1 }),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Couldn't load this day.").assertIsDisplayed()
        composeRule.onNodeWithText("Try again")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, retries)
        composeRule.onNodeWithContentDescription(
            "Glucose chart, 6 h: latest 124, lowest 124, highest 124 mg/dL. " +
                "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0.",
        ).assertIsDisplayed()
    }

    @Test
    fun fullscreenChartShowsTheProgressBarOnlyWhileAnOlderDayLoads() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        val state = mutableStateOf(
            chartState(now, datePickerVisible = false).copy(isLoading = true, isLoadingDay = false),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state.value,
                    actions = actions(),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertDoesNotExist()
        composeRule.runOnIdle { state.value = state.value.copy(isLoadingDay = true) }
        composeRule.waitForIdle()
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertIsDisplayed()
    }

    @Test
    fun fullscreenChartScreenForwardsTheOpenSourcesCallback() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        var sourceClicks = 0
        val state = chartState(now, datePickerVisible = false).copy(
            emptyState = ChartEmptyState.NO_DATA_SOURCE,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = actions(),
                    display = display(today),
                    callbacks = ChartOpenCallbacks(onOpenSources = { sourceClicks += 1 }),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Data sources")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, sourceClicks)
    }

    @Test
    fun fullscreenChartScreenForwardsSourcesAndMarkerCallbacksTogether() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        var sourceClicks = 0
        val opened = mutableListOf<ChartRecordRef>()
        val state = chartState(now, datePickerVisible = false).copy(
            emptyState = ChartEmptyState.NO_DATA_SOURCE,
            events = listOf(
                ChartEvent(
                    id = "bolus-1",
                    utcMs = utc(2026, 12, 15, 13, 20),
                    offsetSeconds = 0,
                    kind = ChartEventKind.BOLUS,
                    dose = InsulinUnits(4.0),
                ),
            ),
        )
        val chartDisplay = display(today)
        val ukDisplay = chartDisplay.copy(
            formatting = chartDisplay.formatting.copy(locale = Locale.UK),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = actions(),
                    display = ukDisplay,
                    callbacks = ChartOpenCallbacks(
                        onOpenSources = { sourceClicks += 1 },
                        onOpenRecord = { opened += it },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Data sources").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("Bolus 4 units, 13:20").performClick()
        composeRule.waitForIdle()
        assertEquals(1, sourceClicks)
        assertEquals(listOf(ChartRecordRef(ChartRecordKind.INSULIN, "bolus-1")), opened)
    }

    @Test
    fun fullscreenChartScreenDrawsTheProvidedChartSlots() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        val reading = reading("a", now - HOUR_MS, 124.0)
        var backgroundDraws = 0
        val slots = ChartSlots(
            background = ChartBackgroundLayer { _, _, _ -> backgroundDraws += 1 },
        )
        val state = chartState(now, datePickerVisible = false).copy(
            points = listOf(ChartPoint.from(reading)),
            emptyState = null,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = actions(),
                    display = display(today),
                    slots = slots,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            val view = composeRule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            view.draw(Canvas(bitmap))
        }
        assertTrue(backgroundDraws > 0)
    }

    @Test
    fun fullscreenChartMinimapDragCallsThePanNavigationCallback() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        val panDeltas = mutableListOf<Long>()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = chartState(now, datePickerVisible = false),
                    actions = actions(
                        navigation = ChartNavigationCallbacks(onPan = { panDeltas += it }),
                    ),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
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
    fun fullscreenChartScreenShowsTheChartEventsInTheCanvas() {
        val today = LocalDate.of(2026, 12, 15)
        val now = utc(2026, 12, 15, 16, 0)
        val reading = reading("a", now - HOUR_MS, 124.0)
        val meal = ChartEvent(
            id = "meal",
            utcMs = now - 2 * HOUR_MS,
            offsetSeconds = 0,
            kind = ChartEventKind.MEAL,
            carbsGrams = 40.0,
            mealText = "Breakfast",
        )
        val state = chartState(now, datePickerVisible = false).copy(
            points = listOf(ChartPoint.from(reading)),
            events = listOf(meal),
            emptyState = null,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = actions(),
                    display = display(today),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(
            "Glucose chart, 6 h: latest 124, lowest 124, highest 124 mg/dL. " +
                "Boluses: 0, basal doses: 0, meals: 1, fingersticks: 0.",
        ).assertIsDisplayed()
    }

    private fun chartState(now: Long, datePickerVisible: Boolean): ChartUiState =
        ChartUiState(
            span = ChartSpan.SIX_HOURS,
            viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
            followingNow = true,
            displayUnit = DisplayUnit.MG_DL,
            points = emptyList(),
            emptyState = ChartEmptyState.NO_READINGS_IN_WINDOW,
            isLoading = false,
            loadError = false,
            navigation = ChartNavigationState(
                loadedRange = ChartLoadedRange(now - 3 * DAY_MS, now),
                datePickerVisible = datePickerVisible,
            ),
        )

    private fun actions(
        onJumpToDate: () -> Unit = {},
        onDatePickerDismissed: () -> Unit = {},
        onDateSelected: (LocalDate) -> Unit = {},
        onRetryLoad: () -> Unit = {},
        navigation: ChartNavigationCallbacks = ChartNavigationCallbacks(),
    ): ChartScreenActions = ChartScreenActions(
        onSpanSelected = {},
        onNow = {},
        onMinimapTap = {},
        onJumpToDate = onJumpToDate,
        onDatePickerDismissed = onDatePickerDismissed,
        onDateSelected = onDateSelected,
        onRetryLoad = onRetryLoad,
        navigation = navigation,
    )

    private fun display(today: LocalDate): ChartDisplay = ChartDisplay(
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(
                Locale.ENGLISH,
                UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"),
            ),
            locale = Locale.ENGLISH,
        ),
        offsetSecondsAt = { 0 },
        today = { today },
    )

    private fun reading(id: String, utcEpochMs: Long, mgDl: Double): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}
