package com.ddiary.ui.full.forecast

import android.graphics.Color as AndroidColor
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartSize
import com.ddiary.ui.chart.ChartViewport
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatIfOverlayLayerDrawTest {
    private val liveViewport = ChartViewport(FORECAST_NOW_MS - THREE_HOURS_MS, FORECAST_NOW_MS + THREE_HOURS_MS)

    private fun geometry(viewport: ChartViewport) = ChartGeometry(
        size = ChartSize(width = PLOT_WIDTH.toFloat(), height = HEIGHT.toFloat()),
        viewport = viewport,
        points = emptyList(),
        formatting = ChartFormatting(DisplayUnit.MG_DL, forecastFormatter, Locale.ENGLISH),
        offsetSecondsAt = { 0 },
    )

    /** The bitmap is wider than the plot, so a drawing past the plot's right edge would show up. */
    private fun render(
        simulated: ForecastUiState.Success?,
        viewport: ChartViewport = liveViewport,
    ): android.graphics.Bitmap {
        val geometry = geometry(viewport)
        val bitmap = ImageBitmap(PLOT_WIDTH + OUTSIDE_WIDTH, HEIGHT)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size((PLOT_WIDTH + OUTSIDE_WIDTH).toFloat(), HEIGHT.toFloat()),
        ) {
            WhatIfOverlayLayer({ simulated }, COLOR, "simulation").draw(this, viewport, geometry)
        }
        return bitmap.asAndroidBitmap()
    }

    private fun drawnPixels(bitmap: android.graphics.Bitmap): List<Int> =
        (0 until bitmap.width).flatMap { x -> (0 until bitmap.height).map { y -> bitmap.getPixel(x, y) } }
            .filter { AndroidColor.alpha(it) >= MIN_ALPHA }

    @Test
    fun nothingIsDrawnWithoutASimulation() {
        assertEquals(emptyList(), drawnPixels(render(null)))
    }

    private fun drawnColumns(bitmap: android.graphics.Bitmap): List<Int> =
        (0 until bitmap.width).filter { x ->
            (0 until HEIGHT).any { y -> AndroidColor.alpha(bitmap.getPixel(x, y)) > 0 }
        }

    @Test
    fun theCurveIsDrawnAtItsTrueTimesForEveryPanPositionAndOnlyInsideThePlot() {
        for (headroomMs in listOf(THREE_HOURS_MS, 2 * HOUR_MS, HOUR_MS, HOUR_MS / 2)) {
            val viewport = ChartViewport(FORECAST_NOW_MS + headroomMs - SIX_HOURS_MS, FORECAST_NOW_MS + headroomMs)
            val geometry = geometry(viewport)
            val bitmap = render(forecastSuccess(points = forecastPoints(mgDl = 120.0)), viewport)

            val xNow = geometry.xFor(FORECAST_NOW_MS).toInt()
            val curveY = geometry.yFor(120.0).toInt()
            val columns = drawnColumns(bitmap)
            assertTrue(columns.min() >= xNow, "nothing left of now when the window ends $headroomMs after it")
            assertTrue(columns.max() < PLOT_WIDTH, "nothing past the plot when the window ends $headroomMs after it")
            assertTrue(
                (curveY - 2..curveY + 2).any { AndroidColor.alpha(bitmap.getPixel(xNow + 2, it)) >= MIN_ALPHA },
                "the curve starts at now when the window ends $headroomMs after it",
            )
        }
    }

    @Test
    fun aWindowThatEndsAtNowOrEarlierDrawsNoCurve() {
        for (headroomMs in listOf(0L, -2 * HOUR_MS)) {
            val viewport = ChartViewport(FORECAST_NOW_MS + headroomMs - SIX_HOURS_MS, FORECAST_NOW_MS + headroomMs)

            assertEquals(emptyList(), drawnColumns(render(forecastSuccess(), viewport)))
        }
    }

    @Test
    fun everyDrawnPixelHasTheOneForecastColourWhateverTheCurve() {
        val low = drawnPixels(render(forecastSuccess(points = forecastPoints(mgDl = 70.0))))
        val high = drawnPixels(render(forecastSuccess(points = forecastPoints(mgDl = 180.0))))

        for (pixel in low + high) {
            assertTrue(abs(AndroidColor.red(pixel) - COLOR_RED) <= TOLERANCE, "red of $pixel")
            assertTrue(abs(AndroidColor.green(pixel) - COLOR_GREEN) <= TOLERANCE, "green of $pixel")
            assertTrue(abs(AndroidColor.blue(pixel) - COLOR_BLUE) <= TOLERANCE, "blue of $pixel")
        }
        assertTrue(low.isNotEmpty() && high.isNotEmpty())
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val THREE_HOURS_MS = 3 * HOUR_MS
        const val SIX_HOURS_MS = 6 * HOUR_MS
        const val PLOT_WIDTH = 360
        const val OUTSIDE_WIDTH = 150
        const val HEIGHT = 260
        const val COLOR_RED = 51
        const val COLOR_GREEN = 102
        const val COLOR_BLUE = 204
        const val TOLERANCE = 6
        const val MIN_ALPHA = 64
        val COLOR = Color(red = COLOR_RED, green = COLOR_GREEN, blue = COLOR_BLUE)
    }
}
