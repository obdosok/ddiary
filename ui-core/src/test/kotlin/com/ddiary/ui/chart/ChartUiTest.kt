package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import androidx.compose.ui.unit.Density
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
                    onSpanSelected = { selected = it },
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
    fun rangeChipsWrapAtLargeFont() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    Box(modifier = Modifier.width(220.dp)) {
                        chartRangeBar(selectedSpan = ChartSpan.SIX_HOURS, onSpanSelected = {})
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
        val summary = "Glucose chart, 6 h: latest 120, lowest 100, highest 150 mg/dL. "
        composeRule.onAllNodesWithContentDescription(summary).assertCountEquals(1)
        composeRule.onNodeWithContentDescription(summary)
            .assertIsDisplayed()
            .assertHeightIsAtLeast(160.dp)
    }

    @Test
    fun readoutIsHiddenByDefaultAndShowsTheSnappedReadingAfterLongPressDrag() {
        val now = utc(2026, 12, 15, 16, 0)
        val target = point(utc(2026, 12, 15, 13, 20), 124.0)
        val content = canvasState(now = now, points = listOf(target), locale = Locale.UK)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 240.dp).testTag("chart")) {
                    glucoseChartCanvas(content = content, modifier = Modifier.matchParentSize())
                    chartReadout(content = content, modifier = Modifier.matchParentSize())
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
    }

    @Test
    fun theEmptyWindowTextAndNoSourceTextRenderWithAnOptionalSourcesButton() {
        val now = utc(2026, 12, 15, 16, 0)
        val empty = canvasState(now = now, points = emptyList())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                glucoseChartCanvas(content = empty.copy(emptyState = ChartEmptyState.NO_READINGS_IN_WINDOW))
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No glucose readings in this period").assertIsDisplayed()
        composeRule.onNodeWithText("Data sources").assertDoesNotExist()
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
                    onOpenSources = { clicks += 1 },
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

    private fun formatting(locale: Locale = Locale.ENGLISH): ChartFormatting = ChartFormatting(
        unit = DisplayUnit.MG_DL,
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
    ): ChartCanvasState = ChartCanvasState(
        points = points,
        viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
        span = ChartSpan.SIX_HOURS,
        formatting = formatting(locale),
        offsetSecondsAt = { 0 },
    )

    private fun point(
        utcMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): ChartPoint = ChartPoint(
        utcMs = utcMs,
        offsetSeconds = 0,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        strand = "local_companion",
    )

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
}
