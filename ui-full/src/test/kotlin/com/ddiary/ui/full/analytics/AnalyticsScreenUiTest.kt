package com.ddiary.ui.full.analytics

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.AmbulatoryGlucoseProfile
import com.ddiary.insights.AnalyticsPeriod
import com.ddiary.insights.Sufficiency
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h2000dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalyticsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val selected = mutableListOf<AnalyticsPeriod>()
    private var retries = 0

    @Test
    fun noDataShowsOnlyTheEmptyCardAfterTheChips() {
        show(AnalyticsUiState(metrics = noData()))
        text("No sensor data in the last 14 days").assertIsDisplayed()
        text("Analytics appears once CGM readings arrive.").assertIsDisplayed()
        text("14 days").assertIsDisplayed()
        assertAbsent("Time in ranges, mg/dL", "Mean", "GMI", "Variability")
        composeRule.onNode(hasContentDescription("Glucose profile", substring = true), useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun lowCoverageShowsTheCardWithThePercentAndTheMetricsBelow() {
        show(AnalyticsUiState(metrics = metrics(Sufficiency.LOW_COVERAGE, coverage = 0.63)))
        text(
            "Not enough data: the sensor ran 63% of the period; reliable metrics need at least 70%. " +
                "The numbers below use what there is.",
        ).assertIsDisplayed()
        text("Time in ranges, mg/dL").assertIsDisplayed()
        assertAbsent("7 days is shorter than the recommended 14; the metrics can change a lot from week to week.")
    }

    @Test
    fun shortPeriodShowsItsCard() {
        show(AnalyticsUiState(metrics = metrics(Sufficiency.SHORT_PERIOD, AnalyticsPeriod.DAYS_7)))
        text("7 days is shorter than the recommended 14; the metrics can change a lot from week to week.")
            .assertIsDisplayed()
    }

    @Test
    fun enoughShowsNeitherCardAndEveryElement() {
        show(AnalyticsUiState(metrics = metrics()))
        assertAbsent("7 days is shorter than the recommended 14; the metrics can change a lot from week to week.")
        text("Not enough data", substring = true).assertDoesNotExist()
        text("Time in ranges, mg/dL").assertIsDisplayed()
        text("Mean").assertIsDisplayed()
        text("GMI").assertIsDisplayed()
        text("7.1%").assertIsDisplayed()
        text("54 mmol/mol").assertIsDisplayed()
        text("29%").assertIsDisplayed()
        text("AGP: all days of the period on one 24 hours").assertIsDisplayed()
        text("median").assertIsDisplayed()
        text("25–75%").assertIsDisplayed()
        text("5–95%").assertIsDisplayed()
        text("target range").assertIsDisplayed()
        text("13 days with data", substring = true).assertIsDisplayed()
        text("A description of recorded data", substring = true).assertIsDisplayed()
    }

    @Test
    fun anEmptyAgpBinStillDrawsTheChartAndAnAllEmptyProfileShowsTheNote() {
        val gaps = List(96) { if (it in 30..40 || it == 90) null else bin(120.0 + it) }
        show(AnalyticsUiState(metrics = metrics().copy(agp = AmbulatoryGlucoseProfile(gaps))))
        composeRule.onNode(
            hasContentDescription("Glucose profile over 14 days", substring = true),
            useUnmergedTree = true,
        ).assertIsDisplayed()
        assertAbsent("The profile needs readings from at least 5 days at each time of day.")

        show(AnalyticsUiState(metrics = metrics().copy(agp = profile(null))))
        text("The profile needs readings from at least 5 days at each time of day.").assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Glucose profile", substring = true), useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun milligramsShowInRowsAndTheMeanTile() {
        show(AnalyticsUiState(metrics = metrics()), DisplayUnit.MG_DL)
        text("> 250").assertIsDisplayed()
        text("> 180").assertIsDisplayed()
        text("70–180").assertIsDisplayed()
        text("< 70").assertIsDisplayed()
        text("< 54").assertIsDisplayed()
        text("154").assertIsDisplayed()
        text("mg/dL").assertIsDisplayed()
    }

    @Test
    fun mmolShowsConvertedRowsAndTheMeanTile() {
        show(AnalyticsUiState(metrics = metrics()), DisplayUnit.MMOL_L)
        text("Time in ranges, mmol/L").assertIsDisplayed()
        text("> 13.9").assertIsDisplayed()
        text("> 10.0").assertIsDisplayed()
        text("3.9–10.0").assertIsDisplayed()
        text("< 3.9").assertIsDisplayed()
        text("< 3.0").assertIsDisplayed()
        text("8.5").assertIsDisplayed()
        text("mmol/L").assertIsDisplayed()
    }

    @Test
    fun missingGmiShowsADashAndTheDaysHint() {
        show(AnalyticsUiState(metrics = metrics().copy(gmiPercent = null, gmiMmolPerMol = null)))
        text("—").assertIsDisplayed()
        text("needs 10 days of data").assertIsDisplayed()
        assertAbsent("54 mmol/mol")
    }

    @Test
    fun theDefaultRangeShowsAllSixGoalsAndAnotherRangeHidesTheTiedThree() {
        show(AnalyticsUiState(metrics = metrics(targetRange = range(70.0, 180.0))))
        text("goal > 70%").assertIsDisplayed()
        text("goal < 4% together").assertIsDisplayed()
        text("goal < 25% together").assertIsDisplayed()
        text("goal < 1%").assertIsDisplayed()
        text("goal < 5%").assertIsDisplayed()
        text("goal ≤ 36%", substring = true).assertIsDisplayed()

        show(AnalyticsUiState(metrics = metrics(targetRange = range(80.0, 160.0))))
        assertAbsent("goal > 70%", "goal < 4% together", "goal < 25% together")
        text("goal < 1%").assertIsDisplayed()
        text("goal < 5%").assertIsDisplayed()
        text("goal ≤ 36%", substring = true).assertIsDisplayed()
        text("80–160").assertIsDisplayed()
        text("> 160").assertIsDisplayed()
        text("< 80").assertIsDisplayed()
    }

    @Test
    fun aTinyShareReadsLessThanOnePercent() {
        show(AnalyticsUiState(metrics = metrics()))
        text("<1%").assertIsDisplayed()
    }

    @Test
    fun aBandRowReadsAsOneItemWithRangeShareAndGoal() {
        show(AnalyticsUiState(metrics = metrics()))
        composeRule.onNodeWithContentDescription("In range, 70–180 mg/dL, 69%, goal > 70%").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Very low, < 54 mg/dL, <1%, goal < 1%").assertIsDisplayed()
        show(AnalyticsUiState(metrics = metrics(targetRange = range(80.0, 160.0))))
        composeRule.onNodeWithContentDescription("In range, 80–160 mg/dL, 69%").assertIsDisplayed()
    }

    @Test
    fun theAgpChartReadsItsDescription() {
        show(AnalyticsUiState(metrics = metrics()))
        composeRule.onNode(
            hasContentDescription(
                "Glucose profile over 14 days: median lowest 100\u00A0mg/dL at 00:00, highest 195\u00A0mg/dL at 23:45",
                substring = true,
            ),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun aChipTapReportsItsPeriodAndChipsAreTouchSized() {
        show(AnalyticsUiState(metrics = metrics()))
        button("30 days").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(AnalyticsPeriod.DAYS_30), selected)
    }

    @Test
    fun loadingShowsTheProgressIndicatorAndKeepsThePreviousResult() {
        show(AnalyticsUiState())
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        assertAbsent("Time in ranges, mg/dL")

        show(AnalyticsUiState(metrics = metrics(), tappedPeriod = AnalyticsPeriod.DAYS_30))
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        text("Time in ranges, mg/dL").assertIsDisplayed()
    }

    @Test
    fun theErrorBannerOffersRetryAndKeepsTheLastResult() {
        show(AnalyticsUiState(metrics = metrics(), error = true))
        text("Couldn't load analytics.").assertIsDisplayed()
        text("Time in ranges, mg/dL").assertIsDisplayed()
        button("Retry").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
    }

    private val shown = mutableStateOf<Pair<AnalyticsUiState, DisplayUnit>?>(null)
    private var started = false

    private fun show(state: AnalyticsUiState, unit: DisplayUnit = DisplayUnit.MG_DL) {
        shown.value = state to unit
        if (!started) {
            started = true
            composeRule.setContent {
                DdiaryTheme(darkTheme = false) {
                    shown.value?.let { (current, currentUnit) ->
                        analyticsScreen(current, currentUnit, AnalyticsActions({ selected += it }, { retries += 1 }))
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun tilesStayInARowBelowFontScaleOnePointThreeAndStackFromIt() {
        val fontScale = mutableFloatStateOf(1.2f)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.floatValue)) {
                DdiaryTheme(darkTheme = false) {
                    analyticsScreen(AnalyticsUiState(metrics = metrics()), DisplayUnit.MG_DL, AnalyticsActions({}, {}))
                }
            }
        }
        assertEquals(top("Mean"), top("Variability"))
        fontScale.floatValue = 1.3f
        composeRule.waitForIdle()
        assertTrue(top("Variability") > top("Mean"))
    }

    private fun top(label: String) = text(label).getUnclippedBoundsInRoot().top

    private fun text(value: String, substring: Boolean = false) =
        composeRule.onNodeWithText(value, substring = substring, useUnmergedTree = true)

    private fun button(label: String) = composeRule.onNode(hasText(label) and hasClickAction())

    private fun assertAbsent(vararg values: String) =
        values.forEach { text(it).assertDoesNotExist() }
}
