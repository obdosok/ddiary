package com.ddiary.ui.full.home

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.GlucoseTrend
import com.ddiary.insights.RangeStatus
import com.ddiary.insights.TargetRange
import com.ddiary.insights.TrendArrow
import com.ddiary.ui.chart.ChartDisplay
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartUiState
import com.ddiary.ui.screen.home.HomeActions
import com.ddiary.ui.screen.home.HomeAge
import com.ddiary.ui.screen.home.HomeChart
import com.ddiary.ui.screen.home.HomeHeaderFreshness
import com.ddiary.ui.screen.home.HomeHeaderReading
import com.ddiary.ui.screen.home.HomeHeaderSource
import com.ddiary.ui.screen.home.HomeTilesUi
import com.ddiary.ui.screen.home.HomeUiState
import com.ddiary.ui.screen.home.homeScreen
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LevelBHeaderLayoutUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun freshReadingWithFullSlotsPutsArrowAfterTheValueAndDeltaWithAgeOnTheLine() {
        showHome(FRESH_READING)
        assertHeaderLayout(ageText = "5 min ago")
    }

    @Test
    fun staleReadingWithFullSlotsPutsArrowAfterTheValueAndDeltaWithStaleOnTheLine() {
        showHome(STALE_READING)
        assertHeaderLayout(ageText = "stale · 22 min")
    }

    @Test
    fun readingUnderFiveMinutesShowsOnlyTheDeltaOnTheLine() {
        showHome(FRESH_READING.copy(age = HomeAge.Minutes(2)))
        bounds("+4 in 5 min")
        composeRule.onNodeWithText("2 min ago", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun fullHomeShowsTheLastBolusAndTheCarbLineNextToTheLevelBTile() {
        showHome(
            FRESH_READING,
            tiles = EMPTY_TILES.copy(
                insulinDoseText = "7",
                insulinAge = HomeAge.HoursMinutes(1, 10),
                insulinDosePluralCount = 7,
                carbsLast24hText = "150",
            ),
        )
        composeRule.onNodeWithContentDescription("Insulin, 7 units, 1 hour 10 minutes ago").assertIsDisplayed()
        composeRule.onNodeWithText("1 h 10 m", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("150 g", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun freshReadingAtFontScaleTwoKeepsTheInfoButtonClearOfTheValueArrowAndBadge() {
        showHome(FRESH_READING, fontScale = 2f)
        assertCornerStaysClear("5 min ago")
    }

    @Test
    fun staleReadingAtFontScaleTwoKeepsTheInfoButtonClearOfTheValueArrowAndBadge() {
        showHome(STALE_READING, fontScale = 2f)
        assertCornerStaysClear("stale · 22 min")
    }

    private fun assertCornerStaysClear(ageText: String) {
        val density = composeRule.density
        val value = bounds("124")
        val arrow = bounds("\u2197")
        val badge = bounds("\u25BC Low")
        val delta = bounds("+4 in 5 min")
        val age = bounds(ageText)
        val info = composeRule.onNodeWithContentDescription("Source and trend")
            .fetchSemanticsNode().boundsInRoot
        val content = composeRule.onNodeWithContentDescription("Glucose 124", substring = true)
            .fetchSemanticsNode().boundsInRoot
        val cardLeft = with(density) { 16.dp.toPx() }
        val cardRight = with(density) { (360 - 16).dp.toPx() }
        val cardBottom = content.bottom + with(density) { 8.dp.toPx() }
        listOf("value" to value, "arrow" to arrow, "badge" to badge).forEach { (name, rect) ->
            assertFalse(info.overlaps(rect), "info button $info must not overlap the $name $rect")
        }
        listOf("value" to value, "arrow" to arrow, "badge" to badge, "delta" to delta, "age" to age, "info" to info)
            .forEach { (name, rect) ->
                assertTrue(
                    rect.left >= cardLeft - 0.5f && rect.right <= cardRight + 0.5f && rect.bottom <= cardBottom + 0.5f,
                    "$name $rect must stay inside the card ($cardLeft..$cardRight, bottom $cardBottom)",
                )
            }
    }

    private fun assertHeaderLayout(ageText: String) {
        val value = bounds("124")
        val arrow = bounds("\u2197")
        val badge = bounds("\u25BC Low")
        val delta = bounds("+4 in 5 min")
        val age = bounds(ageText)
        val info = composeRule.onNodeWithContentDescription("Source and trend")
            .fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        val contentLeft = with(density) { 16.dp.toPx() }
        val contentRight = with(density) { (360 - 16).dp.toPx() }
        assertTrue(value.left >= contentLeft - 0.5f, "header must start inside Home padding")
        assertTrue(value.right <= arrow.left + 0.5f, "trend arrow must follow the value")
        assertTrue(arrow.right <= badge.left + 0.5f, "range badge must follow the trend arrow")
        assertTrue(delta.top >= value.bottom - 0.5f, "the delta line must sit under the value row")
        assertTrue(delta.right <= age.left + 0.5f, "age must follow the delta on the same line")
        assertTrue(age.top < delta.bottom && age.bottom > delta.top, "delta and age share one line")
        assertTrue(info.right <= contentRight + 0.5f, "info button must stay inside Home's content width")
        assertTrue(info.left >= badge.right - 0.5f, "info button sits in the corner, clear of the value row")
    }

    private fun bounds(text: String): Rect = composeRule.onNodeWithText(text, useUnmergedTree = true)
        .fetchSemanticsNode().boundsInRoot

    private fun showHome(
        reading: HomeHeaderReading,
        fontScale: Float = 1f,
        tiles: HomeTilesUi = EMPTY_TILES,
    ) {
        val state = LevelBHomeState(
            range = TargetRange.DEFAULT,
            status = RangeStatus.BELOW,
            trend = GlucoseTrend(delta5MgDl = 4.0, arrow = TrendArrow.RISING),
            timeInRange = null,
        )
        composeRule.setContent {
            val hostDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(hostDensity.density, fontScale = fontScale)) {
                DdiaryTheme(darkTheme = false) {
                    val slots = rememberLevelBChartSlots(
                        state = state,
                        colors = rememberRangeColors(),
                        formatter = formatter,
                        unit = DisplayUnit.MG_DL,
                    )
                    homeScreen(
                        state = homeState(reading, tiles),
                        actions = HomeActions(onRetryLoad = {}),
                        chart = homeChart(),
                        contentPadding = PaddingValues(),
                        slots = slots,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun homeState(reading: HomeHeaderReading, tiles: HomeTilesUi): HomeUiState = HomeUiState(
        isLoading = false,
        latestReading = reading,
        tiles = tiles,
        basalReminder = null,
        loadError = false,
    )

    private fun homeChart(): HomeChart = HomeChart(
        state = ChartUiState(),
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
                formatter = formatter,
                locale = Locale.ENGLISH,
            ),
            offsetSecondsAt = { 0 },
            today = { LocalDate.of(2026, 12, 15) },
        ),
        onFullscreen = {},
    )

    private companion object {
        val EMPTY_TILES = HomeTilesUi(
            insulinDoseText = null,
            insulinAge = null,
            insulinLast24hText = "0",
            insulinDosePluralCount = null,
            insulinLast24hPluralCount = 0,
        )

        val FRESH_READING = HomeHeaderReading(
            valueText = "124",
            unitText = "mg/dL",
            age = HomeAge.Minutes(5),
            isOutOfRange = false,
            source = HomeHeaderSource.COMPANION,
        )

        val STALE_READING = HomeHeaderReading(
            valueText = "124",
            unitText = "mg/dL",
            age = HomeAge.Minutes(22),
            isOutOfRange = false,
            source = HomeHeaderSource.COMPANION,
            freshness = HomeHeaderFreshness.STALE,
        )
    }
}
