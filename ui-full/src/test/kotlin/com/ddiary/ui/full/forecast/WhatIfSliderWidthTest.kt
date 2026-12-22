package com.ddiary.ui.full.forecast

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width as rectWidth
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.chart.ChartRangeBarActions
import com.ddiary.ui.chart.chartRangeBar
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w700dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatIfSliderWidthTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun showRow(rowWidth: Dp, fontScale: Float) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                DdiaryTheme(darkTheme = false) {
                    val chip = ForecastChipControl(true) {}
                    val slot = rememberForecastChartSlot(
                        forecastSuccess(), chip, forecastFormatter, DisplayUnit.MG_DL, StubSimulator,
                    )
                    Box(Modifier.width(rowWidth)) {
                        chartRangeBar(
                            selectedSpan = null,
                            actions = ChartRangeBarActions(
                                onNow = {},
                                onJumpToDate = {},
                                onFullscreen = {},
                                leading = slot.home?.iconRowControl,
                            ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun sliderWidth(rowWidth: Dp, fontScale: Float): Dp {
        showRow(rowWidth, fontScale)
        composeRule.onNodeWithContentDescription(SLIDER).assertHeightIsAtLeast(48.dp)
        return composeRule.onNodeWithContentDescription(SLIDER).getBoundsInRoot().rectWidth
    }

    private fun tapAt(fromLeftPx: Float?, fromRightPx: Float?) {
        composeRule.onNodeWithContentDescription(SLIDER).performTouchInput {
            val x = fromLeftPx ?: (width - (fromRightPx ?: 0f))
            click(Offset(x, centerY))
        }
        composeRule.waitForIdle()
    }

    private fun value(): Float = composeRule.onNodeWithContentDescription(SLIDER)
        .fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test
    fun theEndsOfTheSliderAreTheEndsOfTheTrack() {
        showRow(360.dp, 1.3f)

        tapAt(fromLeftPx = 1f, fromRightPx = null)
        assertEquals(0f, value())
        tapAt(fromLeftPx = null, fromRightPx = 1f)
        assertEquals(WHAT_IF_STEPS.toFloat(), value())
        tapAt(fromLeftPx = null, fromRightPx = null)
        assertEquals(WHAT_IF_STEPS.toFloat(), value())
        composeRule.onNodeWithContentDescription(SLIDER).performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertTrue(kotlin.math.abs(value() - WHAT_IF_STEPS / 2f) <= 1f, "centre tap gives ${value()}")
    }

    @Test
    fun theTrackIsPaintedEdgeToEdgeWithTheThumbInside() {
        val geometry = WhatIfSliderGeometry(widthPx = 400f, thumbRadiusPx = 20f, steps = WHAT_IF_STEPS)

        assertEquals(0f, geometry.trackStartPx)
        assertEquals(400f, geometry.trackEndPx)
        assertEquals(20f, geometry.thumbCentreX(0))
        assertEquals(380f, geometry.thumbCentreX(WHAT_IF_STEPS))
        assertEquals(0, geometry.stepAt(0f))
        assertEquals(WHAT_IF_STEPS, geometry.stepAt(400f))
    }

    @Test
    fun theThumbFollowsTheFingerInPixelsWhileTheValueStaysInSteps() {
        val geometry = WhatIfSliderGeometry(widthPx = 400f, thumbRadiusPx = 20f, steps = WHAT_IF_STEPS)
        val between = geometry.thumbCentreX(3) + 4f

        assertEquals(between, geometry.thumbCentreX(step = 3, fingerX = between))
        assertEquals(3, geometry.stepAt(between))
        assertEquals(20f, geometry.thumbCentreX(step = 0, fingerX = -50f), "the thumb stays inside the track")
        assertEquals(380f, geometry.thumbCentreX(step = WHAT_IF_STEPS, fingerX = 900f))
        val released = geometry.thumbCentreX(step = 3, fingerX = null)
        assertEquals(geometry.thumbCentreX(3), released, "released: on the value")
    }

    @Test
    fun aDragCutShortByTheEndOfTheForecastLeavesTheThumbOnTheValue() {
        var enabled by mutableStateOf(false)
        var step by mutableStateOf(0)
        lateinit var view: View
        composeRule.setContent {
            view = LocalView.current
            DdiaryTheme(darkTheme = false) {
                whatIfSlider(step, enabled, { step = it }, WhatIfSliderText(SLIDER, ""), Modifier.width(300.dp))
            }
        }
        val slider = composeRule.onNodeWithContentDescription(SLIDER)
        val atZero = pixelsOf { view }
        enabled = true
        composeRule.waitForIdle()
        slider.performTouchInput {
            down(centerLeft)
            moveTo(center)
        }
        composeRule.waitForIdle()
        assertTrue(step > 0)
        assertFalse(atZero.contentEquals(pixelsOf { view }), "the thumb has moved")

        enabled = false
        step = 0
        composeRule.waitForIdle()

        assertContentEquals(atZero, pixelsOf { view })
    }

    @Test
    fun onAPhoneAtFontScale13TheSliderTakesTheFreeWidth() {
        val width = sliderWidth(360.dp, 1.3f)

        val leadingArea = 360.dp - ICON_DP.dp * 3
        assertTrue(width >= 100.dp, "slider width $width")
        assertTrue(width.value >= leadingArea.value * 0.4f, "slider width $width of leading area $leadingArea")
    }

    @Test
    fun onAWideRowTheSliderIsNotCapped() {
        assertTrue(sliderWidth(600.dp, 1f) > 200.dp)
    }

    private fun pixelsOf(view: () -> View): IntArray {
        composeRule.waitForIdle()
        return composeRule.runOnUiThread {
            val bitmap = Bitmap.createBitmap(view().width, view().height, Bitmap.Config.ARGB_8888)
            view().draw(Canvas(bitmap))
            IntArray(bitmap.width * bitmap.height).also {
                bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            }
        }
    }

    private object StubSimulator : WhatIfSimulator {
        override suspend fun simulate(units: Double): ForecastUiState.Success = forecastSuccess()
    }

    private companion object {
        const val SLIDER = "Simulation, 0 to 10 units"
        const val ICON_DP = 44
    }
}
