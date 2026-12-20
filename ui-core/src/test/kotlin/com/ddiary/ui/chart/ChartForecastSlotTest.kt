package com.ddiary.ui.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** A forecast takes no pane: it is drawn on the plot's own time axis (UI spec 0016, T10.70). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartForecastSlotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun defaultSlotsCarryNoForecast() {
        assertNull(ChartSlots().forecast)
    }

    @Test
    fun aForecastSlotLeavesThePlotWidthOfAChartWithoutOne() {
        var plain = 0f
        var withForecast = 0f
        var gutters: ChartGutters? = null
        val forecast = ChartForecastSlot(ChartBackgroundLayer { _, _, _ -> }, THREE_HOURS_MS)
        composeRule.setContent {
            gutters = chartGutters(LocalDensity.current)
            DdiaryTheme(darkTheme = false) {
                Column {
                    Box(Modifier.width(CANVAS_DP.dp).height(CANVAS_HEIGHT_DP.dp)) {
                        glucoseChartCanvas(
                            content = content(),
                            slots = ChartSlots(background = { _, _, geometry -> plain = geometry.size.width }),
                        )
                    }
                    Box(Modifier.width(CANVAS_DP.dp).height(CANVAS_HEIGHT_DP.dp)) {
                        glucoseChartCanvas(
                            content = content(),
                            slots = ChartSlots(background = { _, _, geometry -> withForecast = geometry.size.width })
                                .withForecast(forecast),
                        )
                    }
                }
            }
        }
        drawOnce()
        val base = checkNotNull(gutters)
        assertTrue(plain > 0f)
        assertEquals(plain, withForecast, 0.5f)
        assertEquals(CANVAS_DP * composeRule.density.density - base.left - base.right, withForecast, 1f)
    }

    @Test
    fun theForecastLayerSeesTheWholePlotAndTheChartsOwnTimeScale() {
        var layerWidth = 0f
        var xOfNow = 0f
        var xOfEnd = 0f
        val viewport = ChartViewport(NOW_MS - THREE_HOURS_MS, NOW_MS + THREE_HOURS_MS)
        val layer = ChartBackgroundLayer { _: DrawScope, _: ChartViewport, geometry: ChartGeometry ->
            layerWidth = geometry.size.width
            xOfNow = geometry.xFor(NOW_MS)
            xOfEnd = geometry.xFor(NOW_MS + THREE_HOURS_MS)
        }
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Box(Modifier.width(CANVAS_DP.dp).height(CANVAS_HEIGHT_DP.dp)) {
                    glucoseChartCanvas(
                        content = content(viewport),
                        slots = ChartSlots().withForecast(ChartForecastSlot(layer, THREE_HOURS_MS)),
                    )
                }
            }
        }
        drawOnce()
        assertTrue(layerWidth > 0f)
        assertEquals(layerWidth / 2f, xOfNow, 1f)
        assertEquals(layerWidth, xOfEnd, 1f)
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

    private fun content(
        viewport: ChartViewport = ChartViewport.endingAt(NOW_MS, ChartSpan.SIX_HOURS),
    ): ChartCanvasState = ChartCanvasState(
        points = emptyList(),
        viewport = viewport,
        span = ChartSpan.SIX_HOURS,
        formatting = ChartFormatting(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
            locale = Locale.ENGLISH,
        ),
        offsetSecondsAt = { 0 },
    )

    private companion object {
        const val NOW_MS = 1_800_000_000_000L
        const val HOUR_MS = 3_600_000L
        const val THREE_HOURS_MS = 3 * HOUR_MS
        const val CANVAS_DP = 360
        const val CANVAS_HEIGHT_DP = 200
    }
}
