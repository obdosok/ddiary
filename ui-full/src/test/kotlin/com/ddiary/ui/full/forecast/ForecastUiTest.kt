package com.ddiary.ui.full.forecast

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartForecastSlot
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
class ForecastUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: ForecastUiState,
        overlayOn: Boolean = true,
        onChange: (Boolean) -> Unit = {},
    ): ChartForecastSlot {
        var slot: ChartForecastSlot? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val chip = ForecastChipControl(overlayOn, onChange)
                slot = rememberForecastChartSlot(state, chip, forecastFormatter, DisplayUnit.MG_DL)
                Column {
                    slot?.controls?.invoke()
                    slot?.caption?.invoke()
                }
            }
        }
        composeRule.waitForIdle()
        return checkNotNull(slot)
    }

    @Test
    fun successShowsTheCaptionFromTheResultAndTheLineSummary() {
        val slot = show(forecastSuccess())

        composeRule.onNodeWithText("Forecast · model baseline v1 · a picture, not advice").assertExists()
        composeRule.onNodeWithText("Less certain").assertExists()
        composeRule.onNodeWithContentDescription("Forecast, 3 hours", substring = true).assertExists()
        assertNotNull(slot.layer)
        assertTrue(slot.extendMs > 0L)
    }

    @Test
    fun theInsulinCaveatShowsOnlyForTheDefaultCurveAndItsInfoOpensAPopup() {
        show(forecastSuccess(curveHours = 5))

        val caveat = "Using the default insulin curve (5 h). A shorter curve can miss a late low."
        composeRule.onNodeWithText(caveat).assertExists()
        composeRule.onNodeWithContentDescription("About the insulin curve").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("Default insulin curve").assertExists()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.onNodeWithText("Default insulin curve").assertDoesNotExist()
    }

    @Test
    fun aManualOrPersonalCurveHidesTheCaveat() {
        show(forecastSuccess(curveHours = null))

        composeRule.onNodeWithText("Forecast · model baseline v1 · a picture, not advice").assertExists()
        composeRule.onNodeWithContentDescription("About the insulin curve").assertDoesNotExist()
    }

    private fun assertReasonWithoutLine(state: ForecastUiState, text: String) {
        val slot = show(state)

        composeRule.onNodeWithText(text).assertExists()
        assertNull(slot.layer)
        assertEquals(0L, slot.extendMs)
    }

    @Test
    fun insufficientDataShowsItsReasonAndNoLayer() = assertReasonWithoutLine(
        ForecastUiState.InsufficientData,
        "No forecast yet: insulin sensitivity and carbohydrate factor are not set",
    )

    @Test
    fun aStaleForecastShowsTheAgeOfTheReading() = assertReasonWithoutLine(
        ForecastUiState.Stale(25),
        "No forecast: the latest reading is 25 min old",
    )

    @Test
    fun aStaleForecastWithoutAnAgeSaysMoreThanTwentyMinutes() = assertReasonWithoutLine(
        ForecastUiState.Stale(null),
        "No forecast: the latest reading is more than 20 min old",
    )

    @Test
    fun anUnavailableForecastShowsItsReason() = assertReasonWithoutLine(
        ForecastUiState.Unavailable,
        "Forecast unavailable",
    )

    @Test
    fun hiddenStateShowsNoCaptionAndNoLayer() {
        val slot = show(ForecastUiState.Hidden)

        composeRule.onNodeWithText("Forecast", substring = true).assertExists()
        composeRule.onNodeWithText("a picture, not advice", substring = true).assertDoesNotExist()
        assertNull(slot.layer)
    }

    @Test
    fun theChipTogglesIsAtLeast48DpAndRestsOnTheRememberedValue() {
        var value = true
        show(forecastSuccess(), overlayOn = true, onChange = { value = it })

        val chip = composeRule.onNodeWithText("Forecast")
        chip.assertHeightIsAtLeast(48.dp).assertIsEnabled().assertIsSelected().performClick()
        assertEquals(false, value)
    }

    @Test
    fun aChipThatIsOffShowsNoOverlayAndNoCaption() {
        val slot = show(forecastSuccess(), overlayOn = false)

        composeRule.onNodeWithText("Forecast").assertIsNotSelected()
        composeRule.onNodeWithText("a picture, not advice", substring = true).assertDoesNotExist()
        assertNull(slot.layer)
        assertEquals(0L, slot.extendMs)
    }

    @Test
    fun theChipIsDisabledWithoutAForecast() {
        show(ForecastUiState.InsufficientData)

        composeRule.onNodeWithText("Forecast").assertIsNotEnabled()
    }
}
