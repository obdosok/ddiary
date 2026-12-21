package com.ddiary.ui.screen.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityMetric
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.chart.ChartActivityData
import com.ddiary.ui.chart.ChartActivitySample
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.chart.chartGutters
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.extension.HomeTileLine
import com.ddiary.ui.extension.HomeTileSlots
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeOneScreenLayoutUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeFitsOneScreenWithThreeTilesBasalCardAndChart() {
        showHome(baseState())
        assertEquals(0f, homeScrollRange().maxValue(), "Home must not scroll at the default font scale")
        assertMinimapInsideViewport()
    }

    private fun homeScrollRange() = composeRule.onNode(hasScrollAction()).fetchSemanticsNode()
        .config[SemanticsProperties.VerticalScrollAxisRange]

    private fun assertMinimapInsideViewport() {
        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val visibleBottom = rootBounds.bottom - with(composeRule.density) { CONTENT_BOTTOM_DP.dp.toPx() }
        val minimap = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            minimap.bottom <= visibleBottom + 0.5f,
            "minimap bottom ${minimap.bottom} must be inside $visibleBottom",
        )
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun homeKeepsAllFourBlocksAndTheChartMinimumOn360By640() {
        showHome(baseState())
        val minimumCanvas = with(composeRule.density) { MIN_CANVAS_DP.dp.toPx() }
        assertTrue(chartCanvasHeightPx() >= minimumCanvas - 0.5f, "the chart must keep 160 dp")
        composeRule.onNodeWithContentDescription("Glucose 124 mg/dL, Companion, 5 minutes ago").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Insulin, 4 units, 22 minutes ago").assertIsDisplayed()
        composeRule.onNodeWithText("Basal at 15:00").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun homeChartCanvasGrowsByTheBandHeightWhenActivityIsPresent() {
        showHome(baseState(), withActivity = true)
        val density = composeRule.density
        val canvas = chartCanvasHeightPx()
        val gutters = chartGutters(density, bandPresent = true)
        val minimum = with(density) { 200.dp.toPx() }
        assertTrue(canvas >= minimum - 0.5f, "the canvas $canvas px must keep 160 dp + the 40 dp band")
        val plot = canvas - gutters.top - gutters.bottom
        assertTrue(plot >= with(density) { 124.dp.toPx() } - 0.5f, "the glucose plot $plot px must keep 124 dp")
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun theForecastCaptionNeverTakesHeightFromTheGlucosePlot() {
        showHome(baseState(), withActivity = true, forecastCaption = true)
        val density = composeRule.density
        val gutters = chartGutters(density, bandPresent = true)
        val plot = chartCanvasHeightPx() - gutters.top - gutters.bottom
        assertTrue(plot >= with(density) { 124.dp.toPx() } - 0.5f, "the glucose plot $plot px must keep 124 dp")
        composeRule.onNodeWithText("Forecast caption").assertExists()
    }

    @Test
    fun homeWithTheBandStillFitsOneScreenAtTheDefaultFontScale() {
        showHome(baseState(), withActivity = true)
        assertEquals(
            0f,
            homeScrollRange().maxValue(),
            "Home must not scroll with the band; the chart canvas is ${chartCanvasHeightPx()} px high",
        )
    }

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun fullTilesKeepTheGlucosePlotMinimumOn360By640() {
        showHome(baseState(), withActivity = true, fullTiles = true)
        assertPlotAtLeastItsMinimum()
    }

    @Test
    fun fullTilesBandAndChartFitOneScreenAtFontScaleOne() {
        showHome(baseState(), withActivity = true, fullTiles = true)
        assertEquals(0f, homeScrollRange().maxValue(), "Home must not scroll with the full tiles")
        assertPlotAtLeastItsMinimum()
    }

    @Test
    @Config(fontScale = 1.3f)
    fun fullTilesBandAndChartFitOneScreenAtFontScale13() {
        showHome(baseState(), withActivity = true, fullTiles = true)
        assertEquals(0f, homeScrollRange().maxValue(), "Home must not scroll with the full tiles at font scale 1.3")
        assertPlotAtLeastItsMinimum()
    }

    private fun assertPlotAtLeastItsMinimum() {
        val density = composeRule.density
        val gutters = chartGutters(density, bandPresent = true)
        val plotDp = with(density) { (chartCanvasHeightPx() - gutters.top - gutters.bottom).toDp().value }
        assertTrue(plotDp >= 124f - 0.5f, "the glucose plot $plotDp dp must keep 124 dp")
    }

    @Test
    fun tilesAndBasalRowShareTheSameCardEdgesAndGap() {
        showHome(baseState())
        val density = composeRule.density
        val edge = with(density) { 16.dp.toPx() }
        val gap = with(density) { 8.dp.toPx() }
        val tiles = listOf("Insulin, 4 units, 22 minutes ago", "TIR 24 h").map {
            composeRule.onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot
        }
        val basal = composeRule
            .onNodeWithContentDescription("Basal at 15:00, Tresiba, 14 units as scheduled, in 25 minutes")
            .fetchSemanticsNode().boundsInRoot
        val info = composeRule.onNodeWithContentDescription("Source and trend")
            .fetchSemanticsNode().boundsInRoot
        val minimap = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
            .fetchSemanticsNode().boundsInRoot
        val cardInset = with(density) { 12.dp.toPx() }
        assertEquals(edge, minimap.left - cardInset, 0.5f, "chart card left edge")
        assertEquals(tiles.last().right, minimap.right + cardInset, 0.5f, "chart card right edge")
        assertEquals(edge, tiles.first().left, 0.5f)
        assertEquals(edge, basal.left, 0.5f)
        assertEquals(tiles.last().right, basal.right, 0.5f)
        assertEquals(tiles.last().right, info.right, 0.5f)
        assertEquals(gap, basal.top - tiles.first().bottom, 0.5f)
    }

    @Test
    fun threeTilesShareOneRowWithEqualHeightInOrder() {
        showHome(baseState())
        val insulin = composeRule.onNodeWithContentDescription("Insulin, 4 units, 22 minutes ago")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val last24h = composeRule
            .onNodeWithContentDescription("Last 24 hours, 18 units of bolus insulin, 0 grams of carbs")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val tir = composeRule.onNodeWithContentDescription("TIR 24 h")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(insulin.top, last24h.top, 0.5f)
        assertEquals(insulin.top, tir.top, 0.5f)
        assertEquals(insulin.height, last24h.height, 0.5f)
        assertEquals(insulin.height, tir.height, 0.5f)
        assertTrue(
            insulin.left < last24h.left && last24h.left < tir.left,
            "tiles must be ordered Insulin, Last 24 h, TIR",
        )
    }

    @Test
    fun iconsShareOneLineAtTheEndWithTouchTargets() {
        showHome(baseState())
        listOf("3 h", "6 h", "24 h", "3 d").forEach { label ->
            composeRule.onAllNodesWithText(label).assertCountEquals(0)
        }
        assertIconRowFitsOnOneLine(
            icons = listOf("Back to now", "Go to date", "Full screen"),
        )
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h800dp")
    fun iconsShareOneLineAtTheEndInRussian() {
        showHome(baseState())
        assertIconRowFitsOnOneLine(
            icons = listOf("К текущему времени", "Перейти к дате", "На весь экран"),
        )
    }

    @Test
    fun noBasalReminderGivesTheChartCardMoreHeight() {
        val state = mutableStateOf(baseState())
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state.value,
                    actions = HomeActions(onRetryLoad = {}),
                    chart = sampleChart(),
                    contentPadding = PaddingValues(top = CONTENT_TOP_DP.dp, bottom = CONTENT_BOTTOM_DP.dp),
                    slots = baseSlots(),
                )
            }
        }
        composeRule.waitForIdle()
        val withBasal = chartCanvasHeightPx()
        state.value = baseState().copy(basalReminder = null)
        composeRule.waitForIdle()
        val withoutBasal = chartCanvasHeightPx()
        assertTrue(withoutBasal > withBasal, "chart card must grow when the basal card is absent")
    }

    @Test
    fun largeFontScaleScrollsHomeAndKeepsTheCanvasMinimumHeight() {
        composeRule.setContent {
            val hostDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(hostDensity.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    homeScreen(
                        state = baseState(),
                        actions = HomeActions(onRetryLoad = {}),
                        chart = sampleChart(),
                        contentPadding = PaddingValues(top = CONTENT_TOP_DP.dp, bottom = CONTENT_BOTTOM_DP.dp),
                        slots = baseSlots(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val scrollNode = composeRule.onNode(hasScrollAction()).fetchSemanticsNode()
        val range = scrollNode.config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue(range.maxValue() > 0f, "Home must scroll at font scale 2.0")
        val canvasHeight = chartCanvasHeightPx()
        val minimumCanvas = with(composeRule.density) { MIN_CANVAS_DP.dp.toPx() }
        assertTrue(canvasHeight >= minimumCanvas - 0.5f, "canvas height $canvasHeight must keep $minimumCanvas")
    }

    private fun assertIconRowFitsOnOneLine(icons: List<String>) {
        val density = composeRule.density
        val targetPx = with(density) { 48.dp.toPx() }
        val screenRight = with(density) { 360.dp.toPx() }
        val bounds = icons.map {
            composeRule.onNodeWithContentDescription(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        val top = bounds.first().top
        val rightHalf = screenRight / 2
        bounds.forEach { rect ->
            assertTrue(rect.left >= rightHalf, "icons must sit at the end of the row")
            assertEquals(top, rect.top, 0.5f, "icons must share one line")
            assertTrue(rect.width >= targetPx - 0.5f, "control width ${rect.width} must be at least 48 dp")
            assertTrue(rect.height >= targetPx - 0.5f, "control height ${rect.height} must be at least 48 dp")
            assertTrue(rect.right <= screenRight + 0.5f, "control right ${rect.right} must stay inside 360 dp")
        }
    }

    private fun chartCanvasHeightPx(): Float = composeRule
        .onNodeWithContentDescription("Glucose chart", substring = true)
        .fetchSemanticsNode()
        .size
        .height
        .toFloat()

    private fun baseState(): HomeUiState = HomeUiState(
        isLoading = false,
        latestReading = HomeHeaderReading(
            "124",
            "mg/dL",
            HomeAge.Minutes(5),
            false,
            source = HomeHeaderSource.COMPANION,
        ),
        tiles = HomeTilesUi(
            insulinDoseText = "4",
            insulinAge = HomeAge.Minutes(22),
            insulinLast24hText = "18",
            insulinDosePluralCount = 4,
            insulinLast24hPluralCount = 18,
        ),
        basalReminder = BasalReminderUi(
            insulinId = "tresiba",
            standardDose = InsulinUnits(14.0),
            insulinName = "Tresiba",
            doseText = "14",
            dosePluralCount = 14,
            age = HomeAge.Minutes(25),
            isOverdue = false,
            titleText = "Basal at 15:00",
            lineText = "Tresiba · 14 U · in 25 min",
        ),
        loadError = false,
    )

    private fun captionSlot() = ChartForecastSlot(
        extendMs = FORECAST_EXTEND_MS,
        caption = { Text("Forecast caption") },
    )

    private fun baseSlots(fullTiles: Boolean = false): ChartSlots = ChartSlots(
        extraTiles = {
            statTile(
                content = StatTileContent(
                    label = "TIR",
                    valueText = "72%",
                    secondaryText = if (fullTiles) "70–180" else null,
                    extraText = "below 2%".takeIf { fullTiles },
                ),
                contentDescription = "TIR 24 h",
            )
        },
    ).withTiles(HomeTileSlots(insulinLine = HomeTileLine("IOB 2.1", "IOB 2.1").takeIf { fullTiles }))

    private fun showHome(
        state: HomeUiState,
        withActivity: Boolean = false,
        fullTiles: Boolean = false,
        forecastCaption: Boolean = false,
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = state,
                    actions = HomeActions(onRetryLoad = {}),
                    chart = sampleChart(withActivity),
                    contentPadding = PaddingValues(top = CONTENT_TOP_DP.dp, bottom = CONTENT_BOTTOM_DP.dp),
                    slots = baseSlots(fullTiles).let { if (forecastCaption) it.withForecast(captionSlot()) else it },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun sampleChart(withActivity: Boolean = false): HomeChart = HomeChart(
        state = ChartUiState(
            span = ChartSpan.SIX_HOURS,
            viewport = ChartViewport.endingAt(CHART_NOW, ChartSpan.SIX_HOURS),
            followingNow = true,
            displayUnit = DisplayUnit.MG_DL,
            points = listOf(
                ChartPoint.from(
                    GlucoseReading(
                        id = "chart-reading",
                        value = GlucoseValue.fromMgDl(124.0),
                        status = GlucosePlausibilityStatus.OK,
                        eventTime = EventTime(CHART_NOW - HOUR_MS, 0),
                        source = SourceId.LOCAL_COMPANION,
                        externalId = null,
                        updatedAtMs = 0L,
                    ),
                ),
            ),
            emptyState = null,
            isLoading = false,
            loadError = false,
            navigation = ChartNavigationState(
                loadedRange = ChartLoadedRange(CHART_NOW - 3 * DAY_MS, CHART_NOW),
            ),
            activity = if (withActivity) {
                ChartActivityData(
                    samples = listOf(ChartActivitySample(ActivityMetric.HEART_RATE, CHART_NOW - HOUR_MS, 90.0)),
                )
            } else {
                ChartActivityData()
            },
        ),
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

    private companion object {
        const val FORECAST_EXTEND_MS = 3L * 60 * 60 * 1000
        const val HOUR_MS = 60 * 60 * 1_000L
        const val DAY_MS = 24 * HOUR_MS
        const val CONTENT_TOP_DP = 24
        const val CONTENT_BOTTOM_DP = 104
        const val MIN_CANVAS_DP = 160
        const val MINIMAP_DESCRIPTION = "Overview of 3 days. Tap or drag the frame to move there."
        val CHART_NOW: Long =
            LocalDateTime.of(2026, 12, 15, 16, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    }
}
