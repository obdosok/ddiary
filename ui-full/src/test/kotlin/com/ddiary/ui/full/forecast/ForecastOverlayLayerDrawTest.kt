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
class ForecastOverlayLayerDrawTest {
    private val sixHoursMs = 6 * 3_600_000L

    private fun geometry(viewport: ChartViewport) = ChartGeometry(
        size = ChartSize(width = PLOT_WIDTH.toFloat(), height = HEIGHT.toFloat()),
        viewport = viewport,
        points = emptyList(),
        formatting = ChartFormatting(DisplayUnit.MG_DL, forecastFormatter, Locale.ENGLISH),
        offsetSecondsAt = { 0 },
    )

    private fun render(
        viewport: ChartViewport,
        success: ForecastUiState.Success,
    ): Pair<ChartGeometry, android.graphics.Bitmap> {
        val geometry = geometry(viewport)
        val bitmap = ImageBitmap(PLOT_WIDTH + PANE_WIDTH, HEIGHT)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size((PLOT_WIDTH + PANE_WIDTH).toFloat(), HEIGHT.toFloat()),
        ) {
            ForecastOverlayLayer(success, Color.Black).draw(this, viewport, geometry)
        }
        return geometry to bitmap.asAndroidBitmap()
    }

    private fun alphaAt(bitmap: android.graphics.Bitmap, x: Int, y: Int): Int =
        AndroidColor.alpha(bitmap.getPixel(x, y))

    @Test
    fun nothingIsDrawnOverTheRecordedReadingsAndTheBandFadesOutToTheRight() {
        val viewport = ChartViewport(FORECAST_NOW_MS - sixHoursMs, FORECAST_NOW_MS)
        val wide = (0..24).map { ForecastUiPoint(FORECAST_NOW_MS + it * FORECAST_STEP_MS, 100.0, 60.0, 140.0) }
        val (geometry, bitmap) = render(viewport, forecastSuccess(points = wide))

        val leftOfNow = (0 until PLOT_WIDTH).any { x -> (0 until HEIGHT).any { y -> alphaAt(bitmap, x, y) > 0 } }
        assertTrue(!leftOfNow, "the overlay must stay right of now")
        val lineY = geometry.yFor(100.0).toInt()
        val lineRows = lineY - 2..lineY + 2
        assertTrue(lineRows.any { alphaAt(bitmap, PLOT_WIDTH + 2, it) > 0 }, "the line starts at the current value")
        val insideBand = lineY - BAND_OFFSET_PX
        assertTrue(alphaAt(bitmap, PLOT_WIDTH + 5, insideBand) > alphaAt(bitmap, PLOT_WIDTH + 95, insideBand))
    }

    @Test
    fun aForecastStartingJustBeforeNowIsStillClippedToTheRightOfNow() {
        val viewport = ChartViewport(FORECAST_NOW_MS - sixHoursMs, FORECAST_NOW_MS)
        val early = (0..24).map {
            ForecastUiPoint(FORECAST_NOW_MS - EARLY_START_MS + it * FORECAST_STEP_MS, 100.0, 60.0, 140.0)
        }
        val (_, bitmap) = render(viewport, forecastSuccess(points = early))

        val leftOfNow = (0 until PLOT_WIDTH).any { x -> (0 until HEIGHT).any { y -> alphaAt(bitmap, x, y) > 0 } }
        assertTrue(!leftOfNow, "the clip keeps the overlay off the recorded readings")
    }

    @Test
    fun aViewportPannedAwayFromNowDrawsNothing() {
        val viewport = ChartViewport(FORECAST_NOW_MS - 2 * sixHoursMs, FORECAST_NOW_MS - sixHoursMs)
        val (_, bitmap) = render(viewport, forecastSuccess())

        val any = (0 until bitmap.width).any { x -> (0 until HEIGHT).any { y -> alphaAt(bitmap, x, y) > 0 } }
        assertEquals(false, any)
    }

    private companion object {
        const val PLOT_WIDTH = 300
        const val PANE_WIDTH = 150
        const val HEIGHT = 260
        const val BAND_OFFSET_PX = 12
        const val EARLY_START_MS = 10 * 60_000L
    }
}
