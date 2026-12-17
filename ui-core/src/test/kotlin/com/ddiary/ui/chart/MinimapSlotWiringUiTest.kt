package com.ddiary.ui.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.extension.ChartLineStyle
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.chart.ChartScreenActions
import com.ddiary.ui.screen.chart.ChartUiState
import com.ddiary.ui.screen.chart.fullscreenChartScreen
import com.ddiary.ui.screen.home.HomeActions
import com.ddiary.ui.screen.home.HomeChart
import com.ddiary.ui.screen.home.HomeTilesUi
import com.ddiary.ui.screen.home.HomeUiState
import com.ddiary.ui.screen.home.homeScreen
import com.ddiary.ui.theme.DdiaryTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MinimapSlotWiringUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeMinimapUsesTheSlotLineStyleAndDrawsLoadedEventMarks() {
        val invoked = mutableListOf<ChartPoint>()
        val slots = slotSpy(invoked)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                homeScreen(
                    state = homeState(),
                    actions = HomeActions(onRetryLoad = {}),
                    chart = HomeChart(
                        state = chartState(),
                        actions = screenActions(),
                        display = display(),
                        onFullscreen = {},
                    ),
                    contentPadding = PaddingValues(),
                    slots = slots,
                )
            }
        }
        composeRule.waitForIdle()
        assertMinimapUsesSlotsAndMarks(invoked)
    }

    @Test
    fun fullscreenMinimapUsesTheSlotLineStyleAndDrawsLoadedEventMarks() {
        val invoked = mutableListOf<ChartPoint>()
        val slots = slotSpy(invoked)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                fullscreenChartScreen(
                    state = chartState(),
                    actions = screenActions(),
                    display = display(),
                    slots = slots,
                )
            }
        }
        composeRule.waitForIdle()
        assertMinimapUsesSlotsAndMarks(invoked)
    }

    private fun slotSpy(invoked: MutableList<ChartPoint>): ChartSlots = ChartSlots(
        lineStyle = { point ->
            invoked += point
            ChartLineStyle(color = STYLE_COLOR)
        },
    )

    private fun assertMinimapUsesSlotsAndMarks(invoked: List<ChartPoint>) {
        val bounds = composeRule.onNodeWithContentDescription(MINIMAP_DESCRIPTION)
            .fetchSemanticsNode().boundsInRoot
        val bitmap = captureRootBitmap()
        assertTrue(invoked.isNotEmpty(), "lineStyle must be invoked for the minimap line")
        assertTrue(
            invoked.all { it.utcMs < VIEWPORT_START_UTC_MS },
            "main canvas must not invoke lineStyle for points outside the viewport",
        )
        val left = floor(bounds.left).toInt().coerceIn(0, bitmap.width - 1)
        val top = floor(bounds.top).toInt().coerceIn(0, bitmap.height - 1)
        val right = ceil(bounds.right).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = ceil(bounds.bottom).toInt().coerceIn(top + 1, bitmap.height)
        var stylePixels = 0
        var mealPixels = 0
        var insulinPixels = 0
        for (y in top until bottom) {
            for (x in left until right) {
                val pixel = bitmap.getPixel(x, y)
                if (isStyleColor(pixel)) stylePixels += 1
                if (isMealColor(pixel)) mealPixels += 1
                if (isInsulinColor(pixel)) insulinPixels += 1
            }
        }
        assertTrue(stylePixels > 0, "minimap line must use the ChartSlots.lineStyle colour")
        assertTrue(mealPixels > 0, "minimap must draw the loaded meal event as a mark")
        assertTrue(insulinPixels > 0, "minimap must draw the loaded insulin event as a mark")
    }

    private fun captureRootBitmap(): Bitmap {
        lateinit var bitmap: Bitmap
        composeRule.runOnUiThread {
            val content = composeRule.activity.findViewById<ViewGroup>(android.R.id.content)
            val view = content.getChildAt(0)
            assertTrue(view.width > 0 && view.height > 0, "compose root must be laid out")
            bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
        }
        return bitmap
    }

    private fun isStyleColor(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r > 180 && g < 90 && b > 180
    }

    private fun isMealColor(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r < 100 && g in 140..220 && b in 100..195
    }

    private fun isInsulinColor(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return r < 90 && g in 80..180 && b > 180
    }

    private fun homeState(): HomeUiState = HomeUiState(
        isLoading = false,
        latestReading = null,
        tiles = HomeTilesUi(
            insulinDoseText = null,
            insulinAge = null,
            insulinLast24hText = "0",
            insulinDosePluralCount = null,
            insulinLast24hPluralCount = 0,
        ),
        basalReminder = null,
        loadError = false,
    )

    private fun chartState(): ChartUiState = ChartUiState(
        span = ChartSpan.SIX_HOURS,
        viewport = ChartViewport.endingAt(NOW_UTC_MS, ChartSpan.SIX_HOURS),
        followingNow = true,
        displayUnit = DisplayUnit.MG_DL,
        points = listOf(FIRST_POINT, SECOND_POINT),
        events = listOf(
            ChartEvent(
                id = "meal",
                utcMs = LOADED_FROM_UTC_MS + 36 * HOUR_MS,
                offsetSeconds = 0,
                kind = ChartEventKind.MEAL,
                carbsGrams = 40.0,
                mealText = "Breakfast",
            ),
            ChartEvent(
                id = "bolus",
                utcMs = LOADED_FROM_UTC_MS + 48 * HOUR_MS,
                offsetSeconds = 0,
                kind = ChartEventKind.BOLUS,
                dose = InsulinUnits(4.0),
            ),
        ),
        emptyState = null,
        isLoading = false,
        loadError = false,
        navigation = ChartNavigationState(
            loadedRange = ChartLoadedRange(LOADED_FROM_UTC_MS, NOW_UTC_MS),
        ),
    )

    private fun screenActions(): ChartScreenActions = ChartScreenActions(
        onSpanSelected = {},
        onNow = {},
        onMinimapTap = {},
        onJumpToDate = {},
        onDatePickerDismissed = {},
        onDateSelected = {},
        onRetryLoad = {},
    )

    private fun display(): ChartDisplay = ChartDisplay(
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L")),
            locale = Locale.ENGLISH,
        ),
        offsetSecondsAt = { 0 },
        today = { LocalDate.of(2026, 12, 15) },
    )

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
        const val MINIMAP_DESCRIPTION = "Overview of 3 days. Tap or drag the frame to move there."
        val STYLE_COLOR = Color(0xFFFF00FF)
        val NOW_UTC_MS: Long =
            LocalDateTime.of(2026, 12, 15, 16, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val LOADED_FROM_UTC_MS: Long = NOW_UTC_MS - 3 * DAY_MS
        val VIEWPORT_START_UTC_MS: Long = NOW_UTC_MS - 6 * HOUR_MS
        val FIRST_POINT = ChartPoint(
            utcMs = LOADED_FROM_UTC_MS + DAY_MS,
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(100.0),
            status = GlucosePlausibilityStatus.OK,
            strand = SourceId.LOCAL_COMPANION.value,
        )
        val SECOND_POINT = ChartPoint(
            utcMs = LOADED_FROM_UTC_MS + DAY_MS + 5 * 60_000L,
            offsetSeconds = 0,
            value = GlucoseValue.fromMgDl(220.0),
            status = GlucosePlausibilityStatus.OK,
            strand = SourceId.LOCAL_COMPANION.value,
        )
    }
}
