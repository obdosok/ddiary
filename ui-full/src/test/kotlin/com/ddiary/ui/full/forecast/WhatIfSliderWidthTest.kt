package com.ddiary.ui.full.forecast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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

    private fun sliderWidth(rowWidth: Dp, fontScale: Float): Dp {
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
        composeRule.onNodeWithContentDescription(SLIDER).assertHeightIsAtLeast(48.dp)
        return composeRule.onNodeWithContentDescription(SLIDER).getBoundsInRoot().rectWidth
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

    private object StubSimulator : WhatIfSimulator {
        override suspend fun simulate(units: Double): ForecastUiState.Success = forecastSuccess()
    }

    private companion object {
        const val SLIDER = "Simulation, 0 to 10 units"
        const val ICON_DP = 44
    }
}
