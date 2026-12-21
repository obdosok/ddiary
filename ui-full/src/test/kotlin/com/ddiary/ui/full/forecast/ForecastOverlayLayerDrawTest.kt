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
    private fun geometry(viewport: ChartViewport) = ChartGeometry(
        size = ChartSize(width = PLOT_WIDTH.toFloat(), height = HEIGHT.toFloat()),
        viewport = viewport,
        points = emptyList(),
        formatting = ChartFormatting(DisplayUnit.MG_DL, forecastFormatter, Locale.ENGLISH),
        offsetSecondsAt = { 0 },
    )

    /** The bitmap is wider than the plot, so a drawing past the plot's right edge would show up. */
    private fun render(
        viewport: ChartViewport,
        success: ForecastUiState.Success = forecastSuccess(),
    ): Pair<ChartGeometry, android.graphics.Bitmap> {
        val geometry = geometry(viewport)
        val bitmap = ImageBitmap(PLOT_WIDTH + OUTSIDE_WIDTH, HEIGHT)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size((PLOT_WIDTH + OUTSIDE_WIDTH).toFloat(), HEIGHT.toFloat()),
        ) {
            ForecastOverlayLayer(success, Color.Black).draw(this, viewport, geometry)
        }
        return geometry to bitmap.asAndroidBitmap()
    }

    private fun alphaAt(bitmap: android.graphics.Bitmap, x: Int, y: Int): Int =
        AndroidColor.alpha(bitmap.getPixel(x, y))

    private fun drawnColumns(bitmap: android.graphics.Bitmap): List<Int> =
        (0 until bitmap.width).filter { x -> (0 until HEIGHT).any { y -> alphaAt(bitmap, x, y) > 0 } }

    /** A 6 h window whose end is [headroomMs] after now: 3 h is the live position, less is a pan back. */
    private fun windowEndingAfterNow(headroomMs: Long) =
        ChartViewport(FORECAST_NOW_MS + headroomMs - SIX_HOURS_MS, FORECAST_NOW_MS + headroomMs)

    @Test
    fun inTheLivePositionTheWholeThreeHoursAreDrawnRightOfNowInsideThePlot() {
        val (geometry, bitmap) = render(windowEndingAfterNow(THREE_HOURS_MS))

        val xNow = geometry.xFor(FORECAST_NOW_MS).toInt()
        val columns = drawnColumns(bitmap)
        assertTrue(columns.isNotEmpty())
        assertTrue(columns.min() >= xNow, "nothing is drawn over the recorded readings left of now")
        assertTrue(columns.max() < PLOT_WIDTH, "nothing is drawn past the plot")
        assertTrue(columns.any { it >= PLOT_WIDTH - LAST_HOUR_PX }, "the last forecast hour is visible")
        assertTrue((0 until EDGE_ROWS).any { alphaAt(bitmap, xNow, it) > 0 }, "a thin line marks now")
    }

    @Test
    fun panningBackMovesTheForecastWithTheChartAndItStaysVisible() {
        for (headroomMs in listOf(2 * HOUR_MS, HOUR_MS, HALF_HOUR_MS)) {
            val (geometry, bitmap) = render(windowEndingAfterNow(headroomMs))

            val xNow = geometry.xFor(FORECAST_NOW_MS).toInt()
            val lineY = geometry.yFor(100.0).toInt()
            val columns = drawnColumns(bitmap)
            assertTrue(columns.min() >= xNow, "starts at the first point when panned back by $headroomMs")
            assertTrue(columns.max() < PLOT_WIDTH, "clipped to the plot when panned back by $headroomMs")
            assertTrue(
                (lineY - 2..lineY + 2).any { alphaAt(bitmap, xNow + 2, it) > 0 },
                "the line is drawn at its true time when panned back by $headroomMs",
            )
        }
    }

    @Test
    fun aWindowThatEndsAtNowOrEarlierDrawsNothing() {
        for (headroomMs in listOf(0L, -HOUR_MS, -SIX_HOURS_MS)) {
            val (_, bitmap) = render(windowEndingAfterNow(headroomMs))

            assertEquals(emptyList(), drawnColumns(bitmap), "window ending $headroomMs after now")
        }
    }

    @Test
    fun aForecastStartingJustBeforeNowIsDrawnFromItsFirstPointOnly() {
        val early = (0..24).map {
            ForecastUiPoint(FORECAST_NOW_MS - EARLY_START_MS + it * FORECAST_STEP_MS, 100.0, 60.0, 140.0)
        }
        val (geometry, bitmap) = render(windowEndingAfterNow(THREE_HOURS_MS), forecastSuccess(points = early))

        val xFirst = geometry.xFor(FORECAST_NOW_MS - EARLY_START_MS).toInt()
        assertTrue(drawnColumns(bitmap).min() >= xFirst)
    }

    @Test
    fun theBandFadesOutToTheRight() {
        val wide = (0..24).map { ForecastUiPoint(FORECAST_NOW_MS + it * FORECAST_STEP_MS, 100.0, 60.0, 140.0) }
        val (geometry, bitmap) = render(windowEndingAfterNow(THREE_HOURS_MS), forecastSuccess(points = wide))

        val xNow = geometry.xFor(FORECAST_NOW_MS).toInt()
        val insideBand = geometry.yFor(100.0).toInt() - BAND_OFFSET_PX
        assertTrue(alphaAt(bitmap, xNow + 5, insideBand) > alphaAt(bitmap, xNow + 95, insideBand))
    }

    private companion object {
        const val HALF_HOUR_MS = 1_800_000L
        const val HOUR_MS = 3_600_000L
        const val THREE_HOURS_MS = 3 * HOUR_MS
        const val SIX_HOURS_MS = 6 * HOUR_MS
        const val PLOT_WIDTH = 360
        const val OUTSIDE_WIDTH = 150
        const val HEIGHT = 260
        const val LAST_HOUR_PX = 60
        const val EDGE_ROWS = 5
        const val BAND_OFFSET_PX = 12
        const val EARLY_START_MS = 10 * 60_000L
    }
}
