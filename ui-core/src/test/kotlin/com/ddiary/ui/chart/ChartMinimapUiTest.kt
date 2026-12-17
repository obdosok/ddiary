package com.ddiary.ui.chart

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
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
class ChartMinimapUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun draggingTheFramePansTheViewportByTheDistanceAcrossTheMinimap() {
        val host = MinimapHost(
            loadedFrom = utc(2026, 12, 12, 16, 0),
            loadedTo = utc(2026, 12, 15, 16, 0),
            initial = ChartViewport(utc(2026, 12, 13, 16, 0), utc(2026, 12, 13, 22, 0)),
        )
        showMinimap(host)
        val minimap = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
        val width = minimap.fetchSemanticsNode().size.width.toFloat()
        val initial = host.viewport
        val frameCenter = 27f / 72f * width
        val movePx = width * 0.2f

        minimap.performTouchInput {
            down(Offset(frameCenter, centerY))
            moveTo(Offset(frameCenter - movePx, centerY))
        }
        composeRule.waitForIdle()
        val expectedDelta = chartMinimapDragDeltaMs(-movePx, width, host.loadedFrom, host.loadedTo)
        assertTrue(host.panDeltas.isNotEmpty() && host.panDeltas.all { it < 0L })
        assertTrue(abs(host.viewport.startUtcMs - (initial.startUtcMs + expectedDelta)) <= 5L)

        val afterFirst = host.viewport
        val movedCenter = (27f / 72f - 0.2f) * width
        minimap.performTouchInput {
            moveTo(Offset(movedCenter - width * 0.05f, centerY))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(host.viewport.startUtcMs < afterFirst.startUtcMs)
    }

    @Test
    fun draggingTheFrameStopsAtNowAndTheOldestLoadedDay() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = utc(2026, 12, 15, 16, 0)
        val host = MinimapHost(
            loadedFrom = loadedFrom,
            loadedTo = loadedTo,
            initial = ChartViewport(loadedFrom + DAY_MS, loadedFrom + DAY_MS + 6 * HOUR_MS),
        )
        showMinimap(host)
        val minimap = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
        val width = minimap.fetchSemanticsNode().size.width.toFloat()

        dragFrame(minimap, frameCenter(host.viewport, loadedFrom, width), width - 1f)
        assertEquals(loadedTo, host.viewport.endUtcMs)
        assertEquals(loadedTo - 6 * HOUR_MS, host.viewport.startUtcMs)

        dragFrame(minimap, frameCenter(host.viewport, loadedFrom, width), 1f)
        assertEquals(loadedFrom, host.viewport.startUtcMs)
        assertEquals(loadedFrom + 6 * HOUR_MS, host.viewport.endUtcMs)
    }

    @Test
    fun aDragStartingOutsideTheFrameDoesNotPan() {
        val host = MinimapHost(
            loadedFrom = utc(2026, 12, 12, 16, 0),
            loadedTo = utc(2026, 12, 15, 16, 0),
            initial = ChartViewport(utc(2026, 12, 13, 16, 0), utc(2026, 12, 13, 22, 0)),
        )
        showMinimap(host)
        val minimap = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
        val width = minimap.fetchSemanticsNode().size.width.toFloat()

        minimap.performTouchInput {
            down(Offset(width * 0.8f, centerY))
            moveTo(Offset(width * 0.3f, centerY))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0, host.panDeltas.size)
        assertEquals(host.initial, host.viewport)
    }

    @Test
    fun aVerticalSwipeOverTheMinimapStillScrollsTheParent() {
        val loadedFrom = utc(2026, 12, 12, 16, 0)
        val loadedTo = loadedFrom + THREE_DAYS_MS
        var scrollState: ScrollState? = null
        val viewport = ChartViewport.endingAt(loadedTo, ChartSpan.SIX_HOURS)
        composeRule.setContent {
            val state = rememberScrollState()
            scrollState = state
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.height(200.dp).verticalScroll(state)) {
                    Column(modifier = Modifier.width(300.dp)) {
                        Spacer(modifier = Modifier.height(50.dp))
                        chartMinimap(
                            state = minimapState(viewport, loadedFrom, loadedTo),
                            onTap = {},
                            onPan = {},
                            modifier = Modifier.testTag(MINIMAP_TAG),
                        )
                        Spacer(modifier = Modifier.height(500.dp))
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(MINIMAP_TAG).performTouchInput {
            down(Offset(centerX, bottom - 1f))
            moveTo(Offset(centerX, centerY))
            moveTo(Offset(centerX, top + 1f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(requireNotNull(scrollState).value > 0)
    }

    private fun showMinimap(host: MinimapHost) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.width(300.dp)) {
                    chartMinimap(
                        state = minimapState(host.viewport, host.loadedFrom, host.loadedTo),
                        onTap = {},
                        onPan = { delta ->
                            host.panDeltas += delta
                            host.viewport = host.viewport.panBy(delta, host.range)
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun dragFrame(
        minimap: SemanticsNodeInteraction,
        fromX: Float,
        toX: Float,
    ) {
        minimap.performTouchInput {
            down(Offset(fromX, centerY))
            moveTo(Offset(toX, centerY))
            up()
        }
        composeRule.waitForIdle()
    }

    private fun frameCenter(viewport: ChartViewport, loadedFrom: Long, width: Float): Float {
        val centerMs = (viewport.startUtcMs + viewport.endUtcMs) / 2L
        return ((centerMs - loadedFrom).toFloat() / THREE_DAYS_MS) * width
    }

    private fun minimapState(
        viewport: ChartViewport,
        loadedFrom: Long,
        loadedTo: Long,
    ): ChartMinimapState = ChartMinimapState(
        points = listOf(
            ChartPoint(
                utcMs = loadedFrom + 12 * HOUR_MS,
                offsetSeconds = 0,
                value = GlucoseValue.fromMgDl(120.0),
                status = GlucosePlausibilityStatus.OK,
                strand = "local_companion",
            ),
        ),
        viewport = viewport,
        loadedFromUtcMs = loadedFrom,
        loadedToUtcMs = loadedTo,
        events = listOf(
            ChartEvent("bolus", loadedFrom + 20 * HOUR_MS, 0, ChartEventKind.BOLUS),
            ChartEvent("meal", loadedFrom + 40 * HOUR_MS, 0, ChartEventKind.MEAL),
        ),
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L")),
            locale = Locale.ENGLISH,
        ),
        offsetSecondsAt = { 0 },
    )

    private class MinimapHost(
        val loadedFrom: Long,
        val loadedTo: Long,
        val initial: ChartViewport,
    ) {
        var viewport by mutableStateOf(initial)
        val panDeltas = mutableListOf<Long>()
        val range = ChartLoadedRange(loadedFrom, loadedTo)
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val THREE_DAYS_MS = 3 * DAY_MS
        const val MINIMAP_DESCRIPTION = "Overview of 3 days. Tap or drag the frame to move there."
        const val MINIMAP_TAG = "minimap"
    }
}
