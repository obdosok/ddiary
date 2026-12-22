package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartUiState
import com.ddiary.ui.screen.chart.fullscreenChartScreen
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
class ChartMarkerTapUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun singleTapOnAnInsulinMarkerOpensItsRecord() {
        val now = utc(2026, 12, 15, 16, 0)
        val events = listOf(bolus("bolus-1", utc(2026, 12, 15, 13, 20), 4.0))
        val opened = mutableListOf<ChartRecordRef>()
        val content = canvasState(now, emptyList(), events)
        showCanvas(content, onOpenRecord = { opened += it })

        tapMarker(content, "event:BOLUS:bolus-1")

        assertEquals(listOf(ChartRecordRef(ChartRecordKind.INSULIN, "bolus-1")), opened)
    }

    @Test
    fun singleTapOnAFingerstickMarkerOpensItsRecord() {
        val now = utc(2026, 12, 15, 16, 0)
        val finger = point(utc(2026, 12, 15, 13, 20), 124.0, isManual = true, id = "finger-1")
        val opened = mutableListOf<ChartRecordRef>()
        val content = canvasState(now, listOf(finger), emptyList())
        showCanvas(content, onOpenRecord = { opened += it })

        tapMarker(content, "fingerstick:finger-1:${finger.utcMs}")

        assertEquals(listOf(ChartRecordRef(ChartRecordKind.FINGERSTICK, "finger-1")), opened)
    }

    @Test
    fun tappingAMealOpensItsRecordAsInsulinDoes() {
        val now = utc(2026, 12, 15, 16, 0)
        val events = listOf(meal("meal-1", utc(2026, 12, 15, 13, 0), "Lunch", 45.0))
        val opened = mutableListOf<ChartRecordRef>()
        val content = canvasState(now, emptyList(), events)
        showCanvas(content, onOpenRecord = { opened += it })

        tapMarker(content, "event:MEAL:meal-1")

        assertEquals(listOf(ChartRecordRef(ChartRecordKind.MEAL, "meal-1")), opened)
        composeRule.onNodeWithText("Lunch · 45 g").assertDoesNotExist()
    }

    @Test
    fun tappingOverlappingMarkersShowsTheMenuAndALineOpensItsRecord() {
        val time = utc(2026, 12, 15, 13, 20)
        val now = utc(2026, 12, 15, 16, 0)
        val events = listOf(
            bolus("bolus-1", time, 4.0),
            bolus("bolus-2", time, 6.0),
        )
        val opened = mutableListOf<ChartRecordRef>()
        val content = canvasState(now, emptyList(), events)
        showCanvas(content, onOpenRecord = { opened += it })

        tapMarker(content, "event:BOLUS:bolus-1")

        composeRule.onNodeWithText("Bolus 4 U · 13:20").assertIsDisplayed()
        composeRule.onNodeWithText("Bolus 6 U · 13:20").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(ChartRecordRef(ChartRecordKind.INSULIN, "bolus-2")), opened)
    }

    @Test
    fun aDragPastTouchSlopPansAndDoesNotFireAMarkerTap() {
        val now = utc(2026, 12, 15, 16, 0)
        val events = listOf(bolus("bolus-1", utc(2026, 12, 15, 13, 20), 4.0))
        val opened = mutableListOf<ChartRecordRef>()
        var panCalls = 0
        val content = canvasState(now, emptyList(), events)
        showCanvas(
            content = content,
            onOpenRecord = { opened += it },
            navigation = ChartNavigationCallbacks(onPan = { panCalls += 1 }),
        )
        val offset = targetOffset(content, "event:BOLUS:bolus-1")

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            down(offset)
            moveTo(offset + Offset(120f, 0f))
            up()
        }
        composeRule.waitForIdle()

        assertTrue(opened.isEmpty())
        assertTrue(panCalls > 0)
    }

    @Test
    fun talkBackExposesOneNodePerVisibleMarkerWithDescriptionsAndEditAction() {
        val now = utc(2026, 12, 15, 16, 0)
        val points = listOf(
            point(utc(2026, 12, 15, 13, 20), 124.0, isManual = true, id = "finger-1"),
            point(utc(2026, 12, 15, 11, 0), 40.0, status = GlucosePlausibilityStatus.LO, id = "lo-1"),
            point(utc(2026, 12, 15, 15, 0), 400.0, status = GlucosePlausibilityStatus.HI, id = "hi-1"),
        )
        val events = listOf(
            bolus("bolus-1", utc(2026, 12, 15, 13, 20), 4.0),
            basal("basal-1", utc(2026, 12, 15, 12, 0), 12.0),
            meal("meal-1", utc(2026, 12, 15, 12, 30), "Lunch", 45.0),
        )
        val opened = mutableListOf<ChartRecordRef>()
        val content = canvasState(now, points, events)
        showCanvas(content, onOpenRecord = { opened += it })

        val bolus = composeRule.onNodeWithContentDescription("Bolus 4 units, 13:20")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        assertEquals("Edit", bolus.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        val finger = composeRule.onNodeWithContentDescription("Fingerstick 124\u00A0mg/dL, 13:20")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        assertEquals("Edit", finger.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        composeRule.onNodeWithContentDescription("Basal 12 units, 12:00").assertIsDisplayed()
        val meal = composeRule.onNodeWithContentDescription("Meal Lunch · 45 g, 12:30")
            .assertIsDisplayed()
        val low = composeRule.onNodeWithContentDescription("low, below sensor range")
            .assertIsDisplayed()
        val high = composeRule.onNodeWithContentDescription("high, above sensor range")
            .assertIsDisplayed()
        assertEquals("Edit", meal.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        assertFalse(low.fetchSemanticsNode().config.contains(SemanticsActions.OnClick))
        assertFalse(high.fetchSemanticsNode().config.contains(SemanticsActions.OnClick))

        bolus.performClick()
        composeRule.waitForIdle()
        assertTrue(opened.contains(ChartRecordRef(ChartRecordKind.INSULIN, "bolus-1")))
    }

    @Test
    fun fullscreenChartScreenForwardsAMarkerTapFromTheReadoutLayer() {
        val now = utc(2026, 12, 15, 16, 0)
        val events = listOf(bolus("bolus-1", utc(2026, 12, 15, 13, 20), 4.0))
        val reading = com.ddiary.diary.GlucoseReading(
            id = "reading-1",
            value = GlucoseValue.fromMgDl(140.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = com.ddiary.domain.EventTime(now - HOUR_MS, utcOffsetSeconds = 0),
            source = com.ddiary.domain.SourceId.LOCAL_COMPANION,
            externalId = null,
            updatedAtMs = 0L,
        )
        val state = ChartUiState(
            span = ChartSpan.SIX_HOURS,
            viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
            followingNow = true,
            displayUnit = DisplayUnit.MG_DL,
            points = listOf(ChartPoint.from(reading)),
            events = events,
            emptyState = null,
            isLoading = false,
            loadError = false,
        )
        val opened = mutableListOf<ChartRecordRef>()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = state,
                    actions = ChartScreenActions(
                        onSpanSelected = {},
                        onNow = {},
                        onMinimapTap = {},
                        onJumpToDate = {},
                        onDatePickerDismissed = {},
                        onDateSelected = {},
                        onRetryLoad = {},
                    ),
                    display = ChartDisplay(
                        formatting = formatting(Locale.UK),
                        offsetSecondsAt = { 0 },
                        today = { LocalDate.of(2026, 12, 15) },
                    ),
                    callbacks = ChartOpenCallbacks(onOpenRecord = { opened += it }),
                )
            }
        }
        composeRule.waitForIdle()
        val bounds = composeRule.onNodeWithContentDescription("Bolus 4 units, 13:20")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        composeRule.onRoot().performTouchInput {
            val center = Offset(bounds.left + bounds.width / 2f, bounds.top + bounds.height / 2f)
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf(ChartRecordRef(ChartRecordKind.INSULIN, "bolus-1")), opened)
    }

    private fun showCanvas(
        content: ChartCanvasState,
        onOpenRecord: (ChartRecordRef) -> Unit,
        navigation: ChartNavigationCallbacks = ChartNavigationCallbacks(),
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 240.dp).testTag(CHART_TAG)) {
                    glucoseChartCanvas(
                        content = content,
                        modifier = Modifier.matchParentSize(),
                        navigation = navigation,
                        callbacks = ChartOpenCallbacks(onOpenRecord = onOpenRecord),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun tapMarker(content: ChartCanvasState, key: String) {
        val offset = targetOffset(content, key)
        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            down(offset)
            up()
        }
        composeRule.waitForIdle()
    }

    private fun targetOffset(content: ChartCanvasState, key: String): Offset {
        val size = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode().size
        val density = composeRule.density
        val gutters = chartGutters(density)
        val geometry = ChartGeometry(
            size = ChartSize(
                width = size.width - gutters.left - gutters.right,
                height = size.height - gutters.top - gutters.bottom,
            ),
            viewport = content.viewport,
            points = content.points,
            formatting = content.formatting,
            offsetSecondsAt = content.offsetSecondsAt,
        )
        val laneInsetPx = with(density) { CHART_MARKER_LANE_CENTER_DP.dp.toPx() }
        val target = chartMarkerTargets(content.events, geometry, laneInsetPx).single { it.key == key }
        return Offset(gutters.left + target.x, gutters.top + target.y)
    }

    private fun formatting(locale: Locale): ChartFormatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
        formatter = GlucoseFormatter(locale, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        locale = locale,
    )

    private fun canvasState(
        now: Long,
        points: List<ChartPoint>,
        events: List<ChartEvent>,
    ): ChartCanvasState = ChartCanvasState(
        points = points,
        viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
        span = ChartSpan.SIX_HOURS,
        formatting = formatting(Locale.UK),
        offsetSecondsAt = { 0 },
        events = events,
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        isManual: Boolean = false,
        id: String = "",
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = if (isManual) "manual" else "local_companion",
        isManual = isManual,
        id = id,
    )

    private fun bolus(id: String, utcMs: Long, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BOLUS,
        dose = InsulinUnits(dose),
    )

    private fun basal(id: String, utcMs: Long, dose: Double): ChartEvent = ChartEvent(
        id = id,
        utcMs = utcMs,
        offsetSeconds = 0,
        kind = ChartEventKind.BASAL,
        dose = InsulinUnits(dose),
    )

    private fun meal(id: String, utcMs: Long, text: String, carbs: Double): ChartEvent = ChartEvent(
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
        const val CHART_TAG = "chart"
        const val HOUR_MS = 3_600_000L
    }
}
