package com.ddiary.ui.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.sleep.SleepStage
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
class ChartSleepUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val now = utc(2026, 12, 15, 8, 0)
    private val sleepStart = now - 5 * HOUR_MS
    private val sleepEnd = now - HOUR_MS
    private val staged = sleepSession(
        id = "night",
        startUtcMs = sleepStart,
        endUtcMs = sleepEnd,
        stages = listOf(
            stageSpan(SleepStage.LIGHT, sleepStart, sleepStart + HOUR_MS),
            stageSpan(SleepStage.DEEP, sleepStart + HOUR_MS, sleepStart + 2 * HOUR_MS + 30 * MINUTE_MS),
            stageSpan(SleepStage.REM, sleepStart + 2 * HOUR_MS + 30 * MINUTE_MS, sleepEnd),
        ),
    )

    @Test
    fun theStageNamesAreReadAsAccessibilityTextWhenTheSessionHasStages() {
        show(ChartSleepData(listOf(staged)))

        composeRule.onAllNodesWithContentDescription(
            "Sleep stages from top to bottom: Awake, REM, Light, Deep",
            substring = true,
        ).assertCountEquals(1)

        val spoken = composeRule.onNodeWithContentDescription("Sleep stages", substring = true)
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertEquals(1, spoken.split("Sleep stages").size - 1)
    }

    @Test
    fun aSessionWithoutStagesAddsNoLegend() {
        show(ChartSleepData(listOf(sleepSession("flat", sleepStart, sleepEnd))))

        composeRule.onAllNodesWithContentDescription("Sleep stages", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Slept 4 h", substring = true).assertCountEquals(1)
    }

    @Test
    fun noSleepMeansNoSleepText() {
        show(ChartSleepData())

        composeRule.onAllNodesWithContentDescription("Slept", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Sleep stages", substring = true).assertCountEquals(0)
    }

    @Test
    fun tappingABarShowsRangeDurationStageMinutesAndSourceOnly() {
        show(ChartSleepData(listOf(staged)))

        tapBar()

        composeRule.onNodeWithText("03:00 to 07:00").assertExists()
        composeRule.onNodeWithText("Slept 4 h").assertExists()
        composeRule.onNodeWithText("Light: 1 h").assertExists()
        composeRule.onNodeWithText("Deep: 1 h 30 min").assertExists()
        composeRule.onNodeWithText("REM: 1 h 30 min").assertExists()
        composeRule.onNodeWithText("Source: Health Connect").assertExists()
        composeRule.onNodeWithText("Awake", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("score", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun aFlatBarShowsNoStageLines() {
        show(ChartSleepData(listOf(sleepSession("flat", sleepStart, sleepEnd, source = SourceId.MANUAL))))

        tapBar()

        composeRule.onNodeWithText("Slept 4 h").assertExists()
        composeRule.onNodeWithText("Source: Manual").assertExists()
        composeRule.onNodeWithText("Deep", substring = true).assertDoesNotExist()
    }

    private fun tapBar() {
        val node = composeRule.onNodeWithTag(CHART_TAG).fetchSemanticsNode()
        val gutters = chartGutters(composeRule.density, bandPresent = false, sleepPresent = true)
        val plotWidth = node.size.width - gutters.left - gutters.right
        val plotHeight = node.size.height - gutters.top - gutters.bottom
        val viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS)
        val x = gutters.left + plotWidth * chartXFor((sleepStart + sleepEnd) / 2, viewport, 1f)
        val y = gutters.top + plotHeight + with(composeRule.density) { 12.dp.toPx() }
        composeRule.onNodeWithTag(CHART_TAG).performTouchInput {
            down(Offset(x, y))
            up()
        }
        composeRule.waitForIdle()
    }

    private fun show(sleep: ChartSleepData) {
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
            sleep = sleep,
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(modifier = Modifier.size(360.dp, 260.dp).testTag(CHART_TAG)) {
                    glucoseChartCanvas(content = content, modifier = Modifier.matchParentSize())
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun utc(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val CHART_TAG = "chart"
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
