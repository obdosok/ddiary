package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import com.ddiary.ui.theme.DdiaryTypography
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
class ChartUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rangeChipsShowTheSelectedSpanAndTapReportsTheNewSpan() {
        var selected: ChartSpan? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                chartRangeBar(
                    selectedSpan = ChartSpan.SIX_HOURS,
                    actions = ChartRangeBarActions(onSpanSelected = { selected = it }),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("6 h")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithText("3 h").assertIsNotSelected()
        composeRule.onNodeWithText("24 h")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(ChartSpan.TWENTY_FOUR_HOURS, selected)
    }

    @Test
    fun rangeChipsShowNoSelectionForAZoomedSpanAndTheNowButtonReportsAClick() {
        var nowClicks = 0
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                chartRangeBar(
                    selectedSpan = null,
                    actions = ChartRangeBarActions(
                        onSpanSelected = {},
                        onNow = { nowClicks += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        listOf("3 h", "6 h", "24 h", "3 d").forEach { label ->
            composeRule.onNodeWithText(label).assertIsNotSelected()
        }
        composeRule.onNodeWithContentDescription("Back to now")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, nowClicks)
    }

    @Test
    fun minimapTapReportsTheTappedTimeAndKeepsA48DpTouchTarget() {
        val now = utc(2026, 12, 15, 16, 0)
        val loadedFrom = now - 3 * DAY_MS
        val state = ChartMinimapState(
            points = listOf(
                point(loadedFrom + DAY_MS, 100.0),
                point(loadedFrom + 2 * DAY_MS, 150.0),
            ),
            viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
            loadedFromUtcMs = loadedFrom,
            loadedToUtcMs = now,
            formatting = formatting(),
            offsetSecondsAt = { 0 },
        )
        var tapped: Long? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.width(360.dp)) {
                    chartMinimap(state = state, onTap = { tapped = it })
                }
            }
        }
        composeRule.waitForIdle()
        val minimap = composeRule.onNodeWithContentDescription(
            "Overview of 3 days. Tap or drag the frame to move there.",
        )
        minimap.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        minimap.performTouchInput {
            down(Offset(centerX, centerY))
            up()
        }
        composeRule.waitForIdle()
        val expected = chartMinimapUtcMs(0.5f, loadedFrom, now)
        val actual = tapped
        assertTrue(actual != null && kotlin.math.abs(actual - expected) <= 2L)
    }

    @Test
    fun theChartTalkBackActionsMoveEarlierAndLater() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(
            now = now,
            points = listOf(point(utc(2026, 12, 15, 13, 0), 120.0)),
        )
        var earlierCalls = 0
        var laterCalls = 0
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(
                    content = content,
                    navigation = ChartNavigationCallbacks(
                        onEarlier = { earlierCalls += 1 },
                        onLater = { laterCalls += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest 120, lowest 120, highest 120 mg/dL. " +
            "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0."
        val actions = composeRule.onNodeWithContentDescription(summary)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(listOf("Earlier", "Later"), actions.map { it.label })
        assertTrue(actions.single { it.label == "Earlier" }.action())
        assertTrue(actions.single { it.label == "Later" }.action())
        assertEquals(1, earlierCalls)
        assertEquals(1, laterCalls)
    }

    @Test
    fun rangeChipsWrapAtLargeFont() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(220.dp)) {
                        chartRangeBar(
                            selectedSpan = ChartSpan.SIX_HOURS,
                            actions = ChartRangeBarActions(onSpanSelected = {}),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val firstTop = composeRule.onNodeWithText("3 h").fetchSemanticsNode().boundsInRoot.top
        val lastTop = composeRule.onNodeWithText("3 d").fetchSemanticsNode().boundsInRoot.top
        assertTrue(lastTop > firstTop, "chips should wrap onto a second line at 2x font")
    }

    @Test
    fun markerLabelsThinByMeasuredWidthAtLargeFontScale() {
        val start = utc(2026, 12, 15, 10, 0)
        var measuredWidth = 0f
        var captured: List<ChartMarker> = emptyList()
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    val measurer = rememberTextMeasurer()
                    val style = DdiaryTypography.from(MaterialTheme.typography).meta
                    val labelWidth = measurer.measure("4 U", style).size.width.toFloat()
                    measuredWidth = labelWidth
                    val widthPx = 600f
                    val viewport = ChartViewport(start, start + ChartSpan.SIX_HOURS.millis)
                    val geometry = ChartGeometry(
                        size = ChartSize(width = widthPx, height = 200f),
                        viewport = viewport,
                        points = emptyList(),
                        formatting = formatting(),
                        offsetSecondsAt = { 0 },
                    )
                    val deltaMs = (labelWidth * 0.75f / widthPx * ChartSpan.SIX_HOURS.millis).toLong()
                    val events = listOf(
                        bolusEvent("bolus-1", start + HOUR_MS, 4.0),
                        bolusEvent("bolus-2", start + HOUR_MS + deltaMs, 6.0),
                    )
                    val content = ChartCanvasState(
                        points = emptyList(),
                        viewport = viewport,
                        span = ChartSpan.SIX_HOURS,
                        formatting = formatting(),
                        offsetSecondsAt = { 0 },
                        events = events,
                    )
                    val canvasLabels = ChartCanvasLabels(
                        lo = "LO",
                        hi = "HI",
                        style = style,
                        textMeasurer = measurer,
                    )
                    captured = chartMarkers(content, geometry, chartEventLabels(), canvasLabels, density)
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(measuredWidth > 0f)
        assertEquals(2, captured.size)
        assertEquals(listOf<String?>("4 U", null), captured.map { it.label })
    }

    @Test
    fun theChartIsOneNodeReadAsTheTalkBackSummaryAndKeepsItsMinimumHeight() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(
            now = now,
            points = listOf(
                point(utc(2026, 12, 15, 11, 0), 100.0),
                point(utc(2026, 12, 15, 12, 0), 150.0),
                point(utc(2026, 12, 15, 13, 0), 120.0),
            ),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = content)
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest 120, lowest 100, highest 150 mg/dL. " +
            "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0."
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
        composeRule.onNodeWithContentDescription(summary)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(160.dp)
    }

    @Test
    fun theTalkBackSummaryNeverShowsLoOrHiReadingsAsNumbers() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(
            now = now,
            points = listOf(
                point(utc(2026, 12, 15, 11, 0), 100.0),
                point(utc(2026, 12, 15, 12, 0), 150.0),
                point(utc(2026, 12, 15, 13, 0), 120.0),
                point(utc(2026, 12, 15, 14, 0), 40.0, GlucosePlausibilityStatus.LO),
                point(utc(2026, 12, 15, 15, 0), 400.0, GlucosePlausibilityStatus.HI),
            ),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = content)
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest 120, lowest 100, highest 150 mg/dL. " +
            "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0."
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
        assertFalse(summary.contains("40"))
        assertFalse(summary.contains("400"))
    }

    @Test
    fun theTalkBackSummaryShowsEmDashesWhenThereAreNoReadings() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(now = now, points = emptyList())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = content)
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest \u2014, lowest \u2014, highest \u2014 mg/dL. " +
            "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0."
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
    }

    @Test
    fun theTalkBackSummaryFormatsMmolPerLitre() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(
            now = now,
            points = listOf(
                point(utc(2026, 12, 15, 11, 0), 100.0),
                point(utc(2026, 12, 15, 12, 0), 150.0),
                point(utc(2026, 12, 15, 13, 0), 120.0),
            ),
            unit = DisplayUnit.MMOL_L,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = content)
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest 6.7, lowest 5.5, highest 8.3 mmol/L. " +
            "Boluses: 0, basal doses: 0, meals: 0, fingersticks: 0."
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
    }

    @Test
    fun theTalkBackSummaryCountsEventsAndFingersticksInTheVisibleWindow() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(
            now = now,
            points = listOf(
                point(utc(2026, 12, 15, 11, 0), 100.0),
                point(utc(2026, 12, 15, 12, 0), 120.0, isManual = true),
                point(utc(2026, 12, 15, 9, 0), 130.0, isManual = true),
            ),
            events = listOf(
                bolusEvent("bolus-1", utc(2026, 12, 15, 10, 30), 4.0),
                bolusEvent("bolus-2", utc(2026, 12, 15, 16, 0), 2.0),
                basalEvent("basal", utc(2026, 12, 15, 11, 0), 12.0),
                mealEvent("meal", utc(2026, 12, 15, 12, 0), 45.0, "Lunch"),
                mealEvent("meal-after", utc(2026, 12, 15, 16, 1), 20.0, "Snack"),
            ),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = content)
            }
        }
        composeRule.waitForIdle()
        val summary = "Glucose chart, 6 h: latest 120, lowest 100, highest 120 mg/dL. " +
            "Boluses: 2, basal doses: 1, meals: 1, fingersticks: 1."
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
    }

    @Test
    fun theReadoutListsEventsWithinFifteenMinutesAfterLongPressDrag() {
        val now = utc(2026, 12, 15, 16, 0)
        val target = point(utc(2026, 12, 15, 13, 20), 124.0)
        val content = canvasState(
            now = now,
            points = listOf(target),
            locale = Locale.UK,
            events = listOf(
                bolusEvent("bolus", utc(2026, 12, 15, 13, 10), 4.0),
                mealEvent("meal", utc(2026, 12, 15, 13, 30), 45.0, "Lunch"),
                basalEvent("outside", utc(2026, 12, 15, 13, 36), 2.0),
            ),
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 240.dp).testTag("chart")) {
                    glucoseChartCanvas(content = content, modifier = Modifier.matchParentSize())
                    chartReadout(content = content, modifier = Modifier.matchParentSize())
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart").performTouchInput {
            val start = Offset(centerX, centerY)
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            moveTo(start + Offset(4f, 0f))
        }
        composeRule.waitForIdle()
        val readoutText = "13:20 · 124\u00A0mg/dL · 4 U bolus · Lunch · 45 g"
        composeRule.onNodeWithText(readoutText).assertIsDisplayed()
    }

    @Test
    fun readoutIsHiddenByDefaultAndShowsTheSnappedReadingAfterLongPressDrag() {
        val now = utc(2026, 12, 15, 16, 0)
        val target = point(utc(2026, 12, 15, 13, 20), 124.0)
        val content = canvasState(now = now, points = listOf(target), locale = Locale.UK)
        var panCalls = 0
        val navigation = ChartNavigationCallbacks(onPan = { panCalls += 1 })
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 240.dp).testTag("chart")) {
                    glucoseChartCanvas(
                        content = content,
                        modifier = Modifier.matchParentSize(),
                        navigation = navigation,
                    )
                    chartReadout(
                        content = content,
                        modifier = Modifier.matchParentSize(),
                        navigation = navigation,
                    )
                }
            }
        }
        val readoutText = "13:20 · 124\u00A0mg/dL"
        composeRule.waitForIdle()
        composeRule.onNodeWithText(readoutText).assertDoesNotExist()

        composeRule.onNodeWithTag("chart").performTouchInput {
            val start = Offset(centerX, centerY)
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            moveTo(start + Offset(4f, 0f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(readoutText).assertIsDisplayed()

        composeRule.onNodeWithTag("chart").performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(readoutText).assertDoesNotExist()
        assertEquals(0, panCalls)
    }

    @Test
    fun theReadoutLabelStaysInsideTheChartAtTheRightEdgeWithALargeFontScale() {
        val now = utc(2026, 12, 15, 16, 0)
        val target = point(now, 124.0)
        val content = canvasState(now = now, points = listOf(target), locale = Locale.UK)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    Box(modifier = Modifier.size(360.dp, 240.dp).testTag("chart")) {
                        glucoseChartCanvas(content = content, modifier = Modifier.matchParentSize())
                        chartReadout(content = content, modifier = Modifier.matchParentSize())
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart").performTouchInput {
            val start = Offset(right - 1f, centerY)
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            moveTo(start + Offset(-4f, 0f))
        }
        composeRule.waitForIdle()
        val readoutText = "16:00 · 124\u00A0mg/dL"
        composeRule.onNodeWithText(readoutText).assertIsDisplayed()
        val chartBounds = composeRule.onNodeWithTag("chart").fetchSemanticsNode().boundsInRoot
        val readoutBounds = composeRule.onNodeWithText(readoutText).fetchSemanticsNode().boundsInRoot
        assertTrue(readoutBounds.left >= chartBounds.left)
        assertTrue(readoutBounds.right <= chartBounds.right)
    }

    @Test
    fun theEmptyWindowTextAndNoSourceTextRenderWithAnOptionalSourcesButton() {
        val now = utc(2026, 12, 15, 16, 0)
        var emptyState by mutableStateOf(ChartEmptyState.NO_READINGS_IN_WINDOW)
        val empty = canvasState(now = now, points = emptyList())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = empty.copy(emptyState = emptyState))
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No glucose readings in this period").assertIsDisplayed()
        composeRule.onNodeWithText("Glucose readings appear here once a data source is connected.")
            .assertDoesNotExist()
        composeRule.onNodeWithText("Data sources").assertDoesNotExist()

        emptyState = ChartEmptyState.NO_DATA_SOURCE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose readings appear here once a data source is connected.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("No glucose readings in this period").assertDoesNotExist()
        composeRule.onNodeWithText("Data sources").assertDoesNotExist()
    }

    @Test
    fun theCanvasForwardsSourcesAndMarkerCallbacksTogether() {
        val now = utc(2026, 12, 15, 16, 0)
        val opened = mutableListOf<ChartRecordRef>()
        var sourceClicks = 0
        val content = canvasState(
            now = now,
            points = emptyList(),
            locale = Locale.UK,
            events = listOf(bolusEvent("bolus-1", utc(2026, 12, 15, 13, 20), 4.0)),
        ).copy(emptyState = ChartEmptyState.NO_DATA_SOURCE)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(
                    content = content,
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
    fun theNoDataSourceStateShowsTheSourcesButtonOnlyWhenTheCallbackIsProvided() {
        val now = utc(2026, 12, 15, 16, 0)
        var clicks = 0
        val empty = canvasState(now = now, points = emptyList())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(
                    content = empty.copy(emptyState = ChartEmptyState.NO_DATA_SOURCE),
                    callbacks = ChartOpenCallbacks(onOpenSources = { clicks += 1 }),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose readings appear here once a data source is connected.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Data sources")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun theNoDataSourceStateHidesTheSourcesButtonWithoutACallback() {
        val now = utc(2026, 12, 15, 16, 0)
        val empty = canvasState(now = now, points = emptyList())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = empty.copy(emptyState = ChartEmptyState.NO_DATA_SOURCE))
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Glucose readings appear here once a data source is connected.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Data sources").assertDoesNotExist()
    }

    private fun formatting(
        locale: Locale = Locale.ENGLISH,
        unit: DisplayUnit = DisplayUnit.MG_DL,
    ): ChartFormatting = ChartFormatting(
        unit = unit,
        formatter = GlucoseFormatter(
            locale,
            UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"),
        ),
        locale = locale,
    )

    private fun canvasState(
        now: Long,
        points: List<ChartPoint>,
        locale: Locale = Locale.ENGLISH,
        unit: DisplayUnit = DisplayUnit.MG_DL,
        events: List<ChartEvent> = emptyList(),
    ): ChartCanvasState = ChartCanvasState(
        points = points,
        viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
        span = ChartSpan.SIX_HOURS,
        formatting = formatting(locale, unit),
        offsetSecondsAt = { 0 },
        events = events,
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        isManual: Boolean = false,
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = if (isManual) "manual" else "local_companion",
        isManual = isManual,
    )

    private fun bolusEvent(id: String, utcMs: Long, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BOLUS,
        dose = InsulinUnits(dose),
    )

    private fun basalEvent(id: String, utcMs: Long, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BASAL,
        dose = InsulinUnits(dose),
    )

    private fun mealEvent(
        id: String,
        utcMs: Long,
        carbs: Double?,
        text: String,
    ): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.MEAL,
        carbsGrams = carbs,
        mealText = text,
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val DAY_MS = 86_400_000L
        const val HOUR_MS = 3_600_000L
    }
}
