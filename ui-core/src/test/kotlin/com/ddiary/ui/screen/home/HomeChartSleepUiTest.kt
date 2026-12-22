package com.ddiary.ui.screen.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.sleep.SleepStage
import com.ddiary.domain.sleep.SleepStageSpan
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartSleepData
import com.ddiary.ui.chart.ChartSleepSession
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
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
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The sleep strip is fullscreen only: the Home card ignores sleep in the chart state (UI spec 0018, D358). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeChartSleepUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val now = LocalDateTime.of(2026, 12, 15, 8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun theHomeChartCardNeverShowsTheSleepStripEvenWhenTheStateHoldsSleep() {
        val night = ChartSleepSession(
            id = "night",
            startUtcMs = now - 5 * HOUR_MS,
            endUtcMs = now - HOUR_MS,
            stages = listOf(SleepStageSpan(SleepStage.DEEP, now - 4 * HOUR_MS, now - 3 * HOUR_MS)),
            source = SourceId.HEALTH_CONNECT,
        )

        show(ChartSleepData(listOf(night)))

        composeRule.onAllNodesWithContentDescription("Sleep stages", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Slept", substring = true).assertCountEquals(0)
    }

    private fun show(sleep: ChartSleepData) {
        val state = ChartUiState(
            span = ChartSpan.SIX_HOURS,
            viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
            displayUnit = DisplayUnit.MG_DL,
            sleep = sleep,
            isLoading = false,
            navigation = ChartNavigationState(loadedRange = ChartLoadedRange(now - 3 * 24 * HOUR_MS, now)),
        )
        val chart = HomeChart(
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
                formatting = ChartFormatting(
                    unit = DisplayUnit.MG_DL,
                    formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L")),
                    locale = Locale.ENGLISH,
                ),
                offsetSecondsAt = { 0 },
                today = { LocalDate.of(2026, 12, 15) },
            ),
            onFullscreen = {},
        )
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeChartCard(chart = chart, slots = ChartSlots(), onOpenSources = null)
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
    }
}
