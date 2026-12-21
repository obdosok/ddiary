package com.ddiary.ui.full.forecast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height as rectHeight
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w360dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ForecastCaptionLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(state: ForecastUiState = forecastSuccess(curveHours = 5)) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, FONT_SCALE)) {
                DdiaryTheme(darkTheme = false) {
                    val chip = ForecastChipControl(true) {}
                    val slot = rememberForecastChartSlot(state, chip, forecastFormatter, DisplayUnit.MG_DL)
                    Box(Modifier.width(360.dp)) { Column { slot.caption?.invoke() } }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertOneShortRow(shownText: String, about: String, hiddenTexts: List<String>) {
        composeRule.onNodeWithText(shownText).assertExists()
        val row = composeRule.onNodeWithContentDescription(about, substring = true).getBoundsInRoot()
        assertTrue(row.rectHeight < MAX_ROW_DP.dp, "caption height ${row.rectHeight}")
        hiddenTexts.forEach { composeRule.onNodeWithText(it, substring = true).assertDoesNotExist() }
        composeRule.onNodeWithContentDescription(about, substring = true).performClick()
    }

    @Test
    fun theCaptionIsOneShortRowAndTheRestOpensOnATap() {
        show()

        assertOneShortRow(
            "Forecast · a picture, not advice",
            "About this forecast",
            listOf("Less certain", "baseline", "default curve"),
        )

        composeRule.onNodeWithText("Model baseline v1").assertExists()
        composeRule.onNodeWithText("Less certain").assertExists()
        composeRule.onNodeWithText("The default curve is a generic 5 h", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w360dp-h891dp")
    fun theRussianCaptionIsOneShortRowToo() {
        show()

        assertOneShortRow(
            "Прогноз · картинка, не совет",
            "О прогнозе",
            listOf("Менее уверенно", "baseline"),
        )

        composeRule.onNodeWithText("Модель baseline v1").assertExists()
        composeRule.onNodeWithText("Менее уверенно").assertExists()
    }

    @Test
    fun theCaptionKeepsAPictureNotAdviceWithoutLegendOrCurveFlag() {
        show(forecastSuccess(curveHours = null, lowConfidenceFromMinutes = null))

        composeRule.onNodeWithText("a picture, not advice", substring = true).assertExists()
    }

    private companion object {
        const val FONT_SCALE = 1.3f
        const val MAX_ROW_DP = 40
    }
}
