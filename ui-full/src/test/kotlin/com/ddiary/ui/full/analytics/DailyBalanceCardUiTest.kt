package com.ddiary.ui.full.analytics

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.ui.full.settings.FixedClock
import com.ddiary.ui.full.settings.RecordingLogger
import com.ddiary.ui.full.settings.SequentialIdGenerator
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val NOTE = "Approximate: it depends on logged food and on basal insulin. " +
    "Days with incomplete data are left out."
private const val FEW_DAYS = "Needs at least 5 days with food, bolus and sensor data."
private const val NO_FACTOR = "Needs a carb factor or body weight in Model parameters."

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DailyBalanceCardUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var retries = 0

    @Test
    fun theChartShowsWithItsTitleLegendsAndNote() {
        show(DailyBalanceState(series(), loading = false))
        text("Daily-balance ISF").assertIsDisplayed()
        text("mg/dL per 1 U · days from 4:00 to 4:00").assertIsDisplayed()
        listOf("one day", "10-day median", "Insulin per day, U", "bolus", "basal", NOTE)
            .forEach { text(it).assertIsDisplayed() }
        chart("10-day median: 36 on 16 Sep, 18 on 10 Dec").assertIsDisplayed()
    }

    @Test
    fun mmolShowsOneDecimal() {
        show(DailyBalanceState(series(), loading = false), unit = DisplayUnit.MMOL_L)
        text("mmol/L per 1 U · days from 4:00 to 4:00").assertIsDisplayed()
        chart("10-day median: 2.0 on 16 Sep, 1.0 on 10 Dec").assertIsDisplayed()
    }

    @Test
    fun underFiveValidDaysTheNoteReplacesTheChartAndTheInsulinStays() {
        show(DailyBalanceState(series(validDays = 4), loading = false))
        text(FEW_DAYS).assertIsDisplayed()
        text("Insulin per day, U").assertIsDisplayed()
        chart("10-day median").assertDoesNotExist()
        text("one day").assertDoesNotExist()
    }

    @Test
    fun withoutInsulinTheFewDaysNoteStandsAlone() {
        val days = series(validDays = 0).days.map { it.copy(bolusUnits = 0.0, basalUnits = 0.0) }
        val empty = DailyBalanceModel.Series(days)
        show(DailyBalanceState(empty, loading = false))
        text(FEW_DAYS).assertIsDisplayed()
        text("Insulin per day, U").assertDoesNotExist()
    }

    @Test
    fun withoutACarbFactorOnlyItsNoteShows() {
        show(DailyBalanceState(DailyBalanceModel.NoCarbFactor, loading = false))
        text(NO_FACTOR).assertIsDisplayed()
        text("Insulin per day, U").assertDoesNotExist()
        chart("10-day median").assertDoesNotExist()
    }

    @Test
    fun aFailureShowsTheErrorWithRetryInsideTheCard() {
        show(DailyBalanceState(loading = false, error = true))
        text("Couldn't load this card.").assertIsDisplayed()
        composeRule.onNode(hasText("Retry") and hasClickAction()).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun theCardIsThereWithoutSensorData() {
        show(DailyBalanceState(series(), loading = false), AnalyticsUiState(metrics = noData()))
        text("No sensor data in the last 14 days").assertIsDisplayed()
        text("Daily-balance ISF").assertIsDisplayed()
    }

    @Test
    fun aSlowOrFailedCardDoesNotTouchTheOtherElements() {
        val analytics = AnalyticsUiState(metrics = metrics())
        show(DailyBalanceState(), analytics)
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        text("Time in ranges, mg/dL").assertIsDisplayed()
        text("A description of recorded data", substring = true).assertIsDisplayed()

        show(DailyBalanceState(loading = false, error = true), analytics)
        text("Time in ranges, mg/dL").assertIsDisplayed()
        text("Couldn't load analytics.").assertDoesNotExist()
    }

    @Test
    fun aPeriodChangeDoesNotReloadTheCard() {
        val source = FakeAnalyticsSource()
        val port = FakeDailyBalancePort()
        source.metricsFlow.tryEmit(metrics())
        val analytics = AnalyticsViewModel(source, SequentialIdGenerator(), FixedClock(NOW_MS), RecordingLogger())
        val balance = DailyBalanceViewModel(port, SequentialIdGenerator(), FixedClock(NOW_MS), RecordingLogger())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { analyticsRoute(analytics, balance, DisplayUnit.MG_DL) }
        }
        composeRule.onNode(hasText("30 days") and hasClickAction()).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(AnalyticsPeriod.DAYS_30), source.selected)
        assertEquals(1, port.loads)
        text("Daily-balance ISF").assertIsDisplayed()
    }

    private val shown = mutableStateOf<Triple<DailyBalanceState, AnalyticsUiState, DisplayUnit>?>(null)
    private var started = false

    private fun show(
        balance: DailyBalanceState,
        analytics: AnalyticsUiState = AnalyticsUiState(metrics = metrics()),
        unit: DisplayUnit = DisplayUnit.MG_DL,
    ) {
        shown.value = Triple(balance, analytics, unit)
        if (!started) {
            started = true
            composeRule.setContent {
                DdiaryTheme(darkTheme = false) {
                    shown.value?.let { (card, state, currentUnit) ->
                        analyticsScreen(state, currentUnit, AnalyticsActions({}, {})) {
                            dailyBalanceCard(card, currentUnit) { retries += 1 }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun chart(description: String) = composeRule.onNode(
        hasContentDescription(description, substring = true),
        useUnmergedTree = true,
    )

    private fun text(value: String, substring: Boolean = false) =
        composeRule.onNodeWithText(value, substring = substring, useUnmergedTree = true)
}
