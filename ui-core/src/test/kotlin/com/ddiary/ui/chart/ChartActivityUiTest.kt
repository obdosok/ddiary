package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.activity.ActivityType
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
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
class ChartActivityUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val now = utc(2026, 12, 15, 16, 0)
    private val sessionStart = now - 3 * HOUR_MS
    private val sessionEnd = now - 2 * HOUR_MS
    private val imported = session("hc", sessionStart, sessionEnd)
    private val manual = ChartActivitySession(
        id = "manual",
        startUtcMs = sessionStart,
        endUtcMs = sessionEnd,
        type = ActivityType.WALKING,
        intensity = ActivityIntensity.LIGHT,
        source = SourceId.MANUAL,
    )

    @Test
    fun theBandDescribesTheVisibleHeartRateOnTheChart() {
        val samples = listOf(62.0, 141.0).mapIndexed { index, bpm ->
            ChartActivitySample(ActivityMetric.HEART_RATE, now - (index + 1) * MINUTE_MS, bpm)
        }
        show(ChartActivityData(samples = samples))

        composeRule.onAllNodesWithContentDescription("Heart rate, 62 to 141 bpm", substring = true).assertCountEquals(1)
    }

    @Test
    fun withoutActivityTheChartHasNoBandText() {
        show(ChartActivityData())

        composeRule.onAllNodesWithContentDescription("bpm", substring = true).assertCountEquals(0)
    }

    @Test
    fun tappingASpanShowsItsDetailsWithoutEditOrDeleteWhenTheHostGivesNone() {
        show(ChartActivityData(sessions = listOf(imported)))

        tapSpan()

        composeRule.onNodeWithText("Running").assertExists()
        composeRule.onNodeWithText("Source: Health Connect").assertExists()
        composeRule.onNodeWithText("60 min").assertExists()
        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
    }

    @Test
    fun aManualSpanOffersEditAndDeleteWhenProvided() {
        val edited = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        show(
            ChartActivityData(sessions = listOf(manual)),
            ChartActivityCallbacks(onEditActivity = { edited += it }, onDeleteActivity = { deleted += it }),
        )

        tapSpan()
        composeRule.onNodeWithText("Intensity: Light").assertExists()
        composeRule.onNodeWithText("Source: Manual").assertExists()
        composeRule.onNodeWithText("Edit").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("manual"), edited)

        tapSpan()
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("manual"), deleted)
    }

    @Test
    fun anImportedSpanOffersDeleteButNeverEdit() {
        show(
            ChartActivityData(sessions = listOf(imported)),
            ChartActivityCallbacks(onEditActivity = {}, onDeleteActivity = {}),
        )

        tapSpan()

        composeRule.onNodeWithText("Edit").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertExists()
    }

    private fun tapSpan() {
        val node = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode()
        val gutters = chartGutters(composeRule.density, bandPresent = true)
        val plotWidth = node.size.width - gutters.left - gutters.right
        val plotHeight = node.size.height - gutters.top - gutters.bottom
        val viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS)
        val x = gutters.left + plotWidth * chartXFor((sessionStart + sessionEnd) / 2, viewport, 1f)
        val y = gutters.top + plotHeight + with(composeRule.density) { 20.dp.toPx() }
        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            down(Offset(x, y))
            up()
        }
        composeRule.waitForIdle()
    }

    private fun show(activity: ChartActivityData, callbacks: ChartActivityCallbacks = ChartActivityCallbacks()) {
        val content = ChartCanvasState(
            points = emptyList(),
            viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
            span = ChartSpan.SIX_HOURS,
            formatting = ChartFormatting(
                unit = DisplayUnit.MG_DL,
                formatter = GlucoseFormatter(Locale.UK, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
                locale = Locale.UK,
            ),
            offsetSecondsAt = { 0 },
            activity = activity,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 240.dp).testTag(CHART_TAG)) {
                    glucoseChartCanvas(
                        content = content,
                        modifier = Modifier.matchParentSize(),
                        callbacks = ChartOpenCallbacks(activity = callbacks),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val CHART_TAG = "chart"
        const val HOUR_MS = 3_600_000L
        const val MINUTE_MS = 60_000L
    }
}
