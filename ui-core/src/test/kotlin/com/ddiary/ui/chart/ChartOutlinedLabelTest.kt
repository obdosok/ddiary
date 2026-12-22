package com.ddiary.ui.chart

import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChartOutlinedLabelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theOutlineDoesNotMakeTheTextItselfThicker() {
        lateinit var view: View
        var outlined by mutableStateOf(false)
        composeRule.setContent {
            view = LocalView.current
            val layout = rememberTextMeasurer().measure("4.5 U", TextStyle(color = Color.Blue, fontSize = 12.sp))
            Canvas(Modifier.size(100.dp)) {
                val topLeft = Offset(30f, 30f)
                if (outlined) {
                    drawChartOutlinedLabel(layout, topLeft, Color.Red)
                } else {
                    drawText(layout, topLeft = topLeft)
                }
            }
        }
        val plain = pixelsOf(view, Color.Blue)
        outlined = true

        assertTrue(plain > 0)
        assertEquals(plain, pixelsOf(view, Color.Blue))
        assertTrue(pixelsOf(view, Color.Red) > 0, "the outline is drawn")
    }

    private fun pixelsOf(view: View, color: Color): Int {
        composeRule.waitForIdle()
        return composeRule.runOnUiThread {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap))
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            pixels.count { it == color.toArgb() }
        }
    }
}
