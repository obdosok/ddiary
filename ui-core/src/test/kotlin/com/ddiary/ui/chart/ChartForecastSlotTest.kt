package com.ddiary.ui.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartBackgroundLayer
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartForecastSlotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun defaultSlotsCarryNoForecastAndKeepTheLevelAGutters() {
        assertNull(ChartSlots().forecast)
        var plain: ChartGutters? = null
        var folded: ChartGutters? = null
        composeRule.setContent {
            val density = LocalDensity.current
            plain = chartGutters(density)
            folded = chartGuttersFor(density, IntSize(CANVAS_WIDTH_PX, CANVAS_HEIGHT_PX), content())
        }
        assertEquals(plain, folded)
    }

    @Test
    fun theForecastPaneIsReservedRightOfNowAndCappedToAShareOfThePlot() {
        var plain: ChartGutters? = null
        var withForecast: ChartGutters? = null
        composeRule.setContent {
            val density = LocalDensity.current
            val size = IntSize(CANVAS_WIDTH_PX, CANVAS_HEIGHT_PX)
            plain = chartGutters(density)
            withForecast = chartGuttersFor(density, size, content(extendMs = THREE_HOURS_MS))
        }
        val base = checkNotNull(plain)
        val gutters = checkNotNull(withForecast)
        val plot = CANVAS_WIDTH_PX - base.left - base.right
        assertEquals(plot * MAX_SHARE, gutters.forecast, 0.5f)
        assertEquals(base.right + gutters.forecast, gutters.right, 0.5f)
    }

    @Test
    fun theForecastLayerSeesTheShrunkenTimeAxisAndMapsTimesRightOfNow() {
        var layerWidth = 0f
        var xAfterNow = 0f
        val layer = ChartBackgroundLayer { _: DrawScope, viewport: ChartViewport, geometry: ChartGeometry ->
            layerWidth = geometry.size.width
            xAfterNow = geometry.xFor(viewport.endUtcMs + HOUR_MS)
        }
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(Modifier.width(CANVAS_DP.dp).height(CANVAS_HEIGHT_DP.dp)) {
                    glucoseChartCanvas(
                        content = content(extendMs = THREE_HOURS_MS),
                        slots = ChartSlots().withForecast(ChartForecastSlot(layer, THREE_HOURS_MS)),
                    )
                }
            }
        }
        drawOnce()
        assertTrue(layerWidth > 0f)
        assertTrue(xAfterNow > layerWidth, "a time after now maps right of the data plot")
    }

    @Test
    fun withoutAForecastSlotTheDataPlotKeepsTheFullWidth() {
        var plotWidth = 0f
        var plainGutters: ChartGutters? = null
        val background = ChartBackgroundLayer { _, _, geometry -> plotWidth = geometry.size.width }
        composeRule.setContent {
            plainGutters = chartGutters(LocalDensity.current)
            DdiaryTheme(darkTheme = false) {
                Box(Modifier.width(CANVAS_DP.dp).height(CANVAS_HEIGHT_DP.dp)) {
                    glucoseChartCanvas(content = content(), slots = ChartSlots(background = background))
                }
            }
        }
        drawOnce()
        val gutters = checkNotNull(plainGutters)
        val canvasPx = CANVAS_DP * composeRule.density.density
        assertEquals(canvasPx - gutters.left - gutters.right, plotWidth, 1f)
    }

    private fun drawOnce() {
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            val view = composeRule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(
                view.width.coerceAtLeast(1),
                view.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            view.draw(Canvas(bitmap))
        }
    }

    private fun content(extendMs: Long = 0L): ChartCanvasState = ChartCanvasState(
        points = emptyList(),
        viewport = ChartViewport.endingAt(NOW_MS, ChartSpan.SIX_HOURS),
        span = ChartSpan.SIX_HOURS,
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
            locale = Locale.ENGLISH,
        ),
        offsetSecondsAt = { 0 },
        forecastExtendMs = extendMs,
    )

    private companion object {
        const val NOW_MS = 1_800_000_000_000L
        const val HOUR_MS = 3_600_000L
        const val THREE_HOURS_MS = 3 * HOUR_MS
        const val MAX_SHARE = 0.3f
        const val CANVAS_WIDTH_PX = 1000
        const val CANVAS_HEIGHT_PX = 400
        const val CANVAS_DP = 360
        const val CANVAS_HEIGHT_DP = 200
    }
}
