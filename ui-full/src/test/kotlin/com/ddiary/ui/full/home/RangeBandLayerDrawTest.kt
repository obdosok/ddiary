package com.ddiary.ui.full.home

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.insights.TargetRange
import com.ddiary.ui.chart.ChartFormatting
import com.ddiary.ui.chart.ChartGeometry
import com.ddiary.ui.chart.ChartSize
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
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
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RangeBandLayerDrawTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L"))

    @Test
    fun bandTintsPixelsInsideItsBoundsOnly() {
        var measured: TextMeasurer? = null
        composeRule.setContent {
            measured = rememberTextMeasurer()
        }
        composeRule.waitForIdle()
        val textMeasurer = checkNotNull(measured)

        val width = 300
        val height = 260
        val geometry = ChartGeometry(
            size = ChartSize(width = width.toFloat(), height = height.toFloat()),
            viewport = ChartViewport(startUtcMs = 0L, endUtcMs = 3_600_000L),
            points = emptyList(),
            formatting = ChartFormatting(unit = DisplayUnit.MG_DL, formatter = formatter, locale = Locale.ENGLISH),
            offsetSecondsAt = { 0 },
        )
        val layer = RangeBandLayer(
            range = TargetRange.DEFAULT,
            colors = RangeColors.light(onSurface = Color.Black, dataGlucose = Color.Black),
            lowLabel = "70",
            highLabel = "180",
            textMeasurer = textMeasurer,
            labelStyle = TextStyle(color = Color.Black, fontSize = 10.sp),
        )
        val bitmap = ImageBitmap(width, height)
        CanvasDrawScope().draw(
            density = Density(1f),
            layoutDirection = LayoutDirection.Ltr,
            canvas = Canvas(bitmap),
            size = Size(width.toFloat(), height.toFloat()),
        ) {
            layer.draw(this, geometry.viewport, geometry)
        }

        val rect = rangeBandRect(geometry, TargetRange.DEFAULT)
        val androidBitmap = bitmap.asAndroidBitmap()
        val inside = androidBitmap.getPixel(10, ((rect.top + rect.bottom) / 2f).toInt())
        val outside = androidBitmap.getPixel(10, (rect.top - 10f).toInt())

        assertTrue(android.graphics.Color.alpha(inside) > 0)
        assertEquals(0, android.graphics.Color.alpha(outside))
    }
}
