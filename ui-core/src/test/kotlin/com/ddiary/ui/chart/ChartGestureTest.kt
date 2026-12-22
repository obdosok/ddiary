package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToLong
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
class ChartGestureTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aLongPressDragPastTouchSlopKeepsTheReadoutAndNeverPans() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(now, listOf(point(utc(2026, 12, 15, 13, 20), 124.0)))
        var panCalls = 0
        var zoomCalls = 0
        val navigation = ChartNavigationCallbacks(
            onPan = { panCalls += 1 },
            onZoom = { _, _ -> zoomCalls += 1 },
        )
        setChart(content, navigation)
        composeRule.waitForIdle()
        val readoutText = "13:20 · 124\u00A0mg/dL"
        composeRule.onNodeWithText(readoutText).assertDoesNotExist()

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            val start = Offset(centerX, centerY)
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            moveTo(start + Offset(120f, 0f))
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(readoutText).assertIsDisplayed()
        assertEquals(0, panCalls)
        assertEquals(0, zoomCalls)

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput { up() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(readoutText).assertDoesNotExist()
    }

    @Test
    fun aPlainDragPastTouchSlopPansWithTheCorrectSignAndDelta() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(now, listOf(point(utc(2026, 12, 15, 13, 20), 124.0)))
        val panDeltas = mutableListOf<Long>()
        var zoomCalls = 0
        val navigation = ChartNavigationCallbacks(
            onPan = { panDeltas += it },
            onZoom = { _, _ -> zoomCalls += 1 },
        )
        setChart(content, navigation)
        composeRule.waitForIdle()
        val size = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode().size
        val gutters = chartGutters(composeRule.density)
        val plotWidth = size.width - gutters.left - gutters.right
        val dragPx = 100f
        val expectedDelta = (-(dragPx / plotWidth) * content.viewport.spanMillis).roundToLong()

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            val start = Offset(centerX, centerY)
            down(start)
            moveTo(start + Offset(dragPx, 0f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(expectedDelta), panDeltas)
        assertTrue(expectedDelta < 0L)
        assertEquals(0, zoomCalls)
    }

    @Test
    fun aTwoFingerPinchZoomsWithTheRightFactorAndAnchor() {
        val now = utc(2026, 12, 15, 16, 0)
        val content = canvasState(now, listOf(point(utc(2026, 12, 15, 13, 20), 124.0)))
        val zoomFactors = mutableListOf<Double>()
        val anchorTimes = mutableListOf<Long>()
        var panCalls = 0
        val navigation = ChartNavigationCallbacks(
            onPan = { panCalls += 1 },
            onZoom = { factor, anchorUtcMs ->
                zoomFactors += factor
                anchorTimes += anchorUtcMs
            },
        )
        setChart(content, navigation)
        composeRule.waitForIdle()
        val size = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode().size
        val gutters = chartGutters(composeRule.density)
        val plotWidth = size.width - gutters.left - gutters.right
        val center = Offset(size.width / 2f, size.height / 2f)
        val fraction = ((center.x - gutters.left) / plotWidth).coerceIn(0f, 1f)
        val expectedAnchor = content.viewport.startUtcMs +
            (fraction * content.viewport.spanMillis).roundToLong()

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            pinch(
                start0 = center - Offset(50f, 0f),
                end0 = center - Offset(100f, 0f),
                start1 = center + Offset(50f, 0f),
                end1 = center + Offset(100f, 0f),
                durationMillis = 200L,
            )
        }
        composeRule.waitForIdle()
        assertTrue(zoomFactors.isNotEmpty())
        val totalZoom = zoomFactors.fold(1.0) { total, factor -> total * factor }
        assertEquals(0.5, totalZoom, 0.001)
        assertTrue(anchorTimes.all { it == expectedAnchor }, "anchors $anchorTimes, expected $expectedAnchor")
        assertEquals(0, panCalls)
    }

    @Test
    fun aDoubleTapAwayFromMarkersZoomsInAtTheTappedTime() {
        val calls = mutableListOf<Pair<Double, Long>>()
        val content = canvasState(utc(2026, 12, 15, 16, 0), emptyList())
        setChart(content, ChartNavigationCallbacks(onZoom = { factor, anchor -> calls += factor to anchor }))
        composeRule.waitForIdle()
        val expected = anchorAt(content, Offset(200f, 100f))

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput { doubleClick(Offset(200f, 100f)) }
        composeRule.waitForIdle()

        assertEquals(listOf(0.5 to expected), calls)
    }

    @Test
    fun twoSlowTapsDoNotZoom() {
        val calls = mutableListOf<Double>()
        val content = canvasState(utc(2026, 12, 15, 16, 0), emptyList())
        setChart(content, ChartNavigationCallbacks(onZoom = { f, _ -> calls += f }))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            click(Offset(200f, 100f))
            advanceEventTime(viewConfiguration.doubleTapTimeoutMillis + 100L)
            click(Offset(200f, 100f))
        }
        composeRule.waitForIdle()

        assertTrue(calls.isEmpty())
    }

    @Test
    fun twoFarTapsDoNotZoom() {
        val calls = mutableListOf<Double>()
        val content = canvasState(utc(2026, 12, 15, 16, 0), emptyList())
        setChart(content, ChartNavigationCallbacks(onZoom = { f, _ -> calls += f }))
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            click(Offset(width * 0.1f, 100f))
            advanceEventTime(50L)
            click(Offset(width * 0.9f, 100f))
        }
        composeRule.waitForIdle()

        assertTrue(calls.isEmpty())
    }

    @Test
    fun aTapOnAMarkerActsAtOnceAndNeverStartsADoubleTap() {
        val calls = mutableListOf<Double>()
        val opened = mutableListOf<ChartRecordRef>()
        val now = utc(2026, 12, 15, 16, 0)
        val bolus = ChartEvent("bolus-1", now - HOUR_MS, 0, ChartEventKind.BOLUS, dose = InsulinUnits(4.0))
        val content = canvasState(now, emptyList()).copy(events = listOf(bolus))
        setChart(content, ChartNavigationCallbacks(onZoom = { f, _ -> calls += f }), opened)
        composeRule.waitForIdle()
        val size = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode().size
        val gutters = chartGutters(composeRule.density)
        val plotWidth = size.width - gutters.left - gutters.right
        val x = gutters.left + plotWidth * (5f / 6f)
        val y = gutters.top + CHART_MARKER_LANE_CENTER_DP * composeRule.density.density

        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            click(Offset(x, y))
            advanceEventTime(50L)
            click(Offset(x, y))
        }
        composeRule.waitForIdle()

        assertTrue(opened.isNotEmpty(), "the marker tap opened its record at once")
        assertTrue(calls.isEmpty())
    }

    private fun anchorAt(content: ChartCanvasState, position: Offset): Long {
        val size = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode().size
        val gutters = chartGutters(composeRule.density)
        val plotWidth = size.width - gutters.left - gutters.right
        val fraction = ((position.x - gutters.left) / plotWidth).coerceIn(0f, 1f)
        return content.viewport.startUtcMs + (fraction * content.viewport.spanMillis).roundToLong()
    }

    private fun setChart(
        content: ChartCanvasState,
        navigation: ChartNavigationCallbacks,
        opened: MutableList<ChartRecordRef> = mutableListOf(),
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                ChartUnderTest(content = content, navigation = navigation, onOpenRecord = { opened += it })
            }
        }
    }

    @Composable
    private fun ChartUnderTest(
        content: ChartCanvasState,
        navigation: ChartNavigationCallbacks,
        onOpenRecord: (ChartRecordRef) -> Unit = {},
    ) {
        Box(modifier = Modifier.size(360.dp, 240.dp).testTag(CHART_TAG)) {
            glucoseChartCanvas(
                content = content,
                modifier = Modifier.matchParentSize(),
                navigation = navigation,
                callbacks = ChartOpenCallbacks(onOpenRecord = onOpenRecord),
            )
            chartReadout(
                content = content,
                modifier = Modifier.matchParentSize(),
                navigation = navigation,
                onOpenRecord = onOpenRecord,
            )
        }
    }

    private fun canvasState(now: Long, points: List<ChartPoint>): ChartCanvasState = ChartCanvasState(
        points = points,
        viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
        span = ChartSpan.SIX_HOURS,
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(
                Locale.UK,
                UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"),
            ),
            locale = Locale.UK,
        ),
        offsetSecondsAt = { 0 },
    )

    private fun point(utcMs: Long, mgDl: Double): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        strand = "local_companion",
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val CHART_TAG = "chart"
        const val HOUR_MS = 3_600_000L
    }
}
