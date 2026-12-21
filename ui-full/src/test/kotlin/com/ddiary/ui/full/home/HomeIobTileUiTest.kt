package com.ddiary.ui.full.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.theme.DdiaryTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeIobTileUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var slots: ChartSlots? = null

    private fun show(iob: HomeIobState?) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels("mg/dL", "mmol/L"))
                val captured = rememberLevelBChartSlots(null, rememberRangeColors(), formatter, DisplayUnit.MG_DL, iob)
                slots = captured
                captured.tiles.insulinOverlay?.invoke()
            }
        }
        composeRule.waitForIdle()
    }

    private fun line() = assertNotNull(slots?.tiles?.insulinLine)

    @Test
    fun theLineShowsOneDecimalInEnglish() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("IOB 2.1", line().text)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theLineUsesTheLocaleSeparatorInRussian() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("IOB 2,1", line().text)
    }

    @Test
    fun belowAHundredthOfAUnitTheLineIsZero() {
        show(HomeIobState.Measured(0.04, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("IOB 0", line().text)
    }

    @Test
    fun aFailedSnapshotShowsADashAndNeverZero() {
        show(HomeIobState.Failed)
        assertEquals("IOB —", line().text)
        assertEquals("IOB, no data", line().spokenSuffix)
    }

    private fun cob() = assertNotNull(slots?.tiles?.foodLine)

    @Test
    fun theCobLineShowsWholeRoundedGrams() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.4))
        assertEquals("COB 24", cob().text)
    }

    @Test
    fun theCobLineRoundsUp() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 23.6))
        assertEquals("COB 24", cob().text)
    }

    @Test
    fun aRealZeroCobIsZero() {
        show(HomeIobState.Measured(0.0, IobCurveOrigin.DEFAULT, 0.0))
        assertEquals("COB 0", cob().text)
    }

    @Test
    fun aFailedSnapshotShowsADashForCobToo() {
        show(HomeIobState.Failed)
        assertEquals("COB —", cob().text)
        assertEquals("COB, no data", cob().spokenSuffix)
    }

    @Test
    fun theCobSpokenTextSaysItIsAnEstimate() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("COB 24 grams not yet absorbed, estimate", cob().spokenSuffix)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theRussianCobSpokenTextSaysItIsAnEstimate() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("COB 24", cob().text)
        assertEquals("COB, ещё не усвоено 24 г, оценка", cob().spokenSuffix)
    }

    @Test
    fun theCobLineNamesNoSpeedClass() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        val shown = (cob().text + cob().spokenSuffix).lowercase()
        listOf("slow", "fast", "медлен", "быстр").forEach { assertEquals(false, it in shown, it) }
    }

    @Test
    fun theSpokenTextNamesTheDefaultCurve() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        assertEquals("IOB 2.1 units of effect still to come, default curve", line().spokenSuffix)
    }

    @Test
    fun theSpokenTextNamesAManualTiming() {
        show(HomeIobState.Measured(1.0, IobCurveOrigin.MANUAL, 24.0))
        assertEquals("IOB 1.0 unit of effect still to come, your timing", line().spokenSuffix)
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theRussianSpokenTextNamesTheCurve() {
        show(HomeIobState.Measured(3.0, IobCurveOrigin.MANUAL, 24.0))
        assertEquals("IOB, ещё впереди 3,0 единицы действия, ваше время", line().spokenSuffix)
    }

    @Test
    fun loadingHasNoLineAndNoTap() {
        show(null)
        assertNull(slots?.tiles?.insulinLine)
        assertNull(slots?.tiles?.insulinOnClick)
        assertNull(slots?.tiles?.insulinOverlay)
        assertNull(slots?.tiles?.foodLine)
    }

    @Test
    fun aTapOpensThePopupWithTheIobTextTheCurveLineAndTheCobText() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        composeRule.onNodeWithText("IOB and COB").assertDoesNotExist()
        composeRule.runOnIdle { assertNotNull(slots?.tiles?.insulinOnClick).invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("IOB and COB").assertIsDisplayed()
        composeRule.onNodeWithText("It is not insulin in the blood", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Curve: default for your insulin").assertIsDisplayed()
        composeRule.onNodeWithText("Close").assertIsDisplayed()
        composeRule.onNodeWithText("Carbs from the last 6 hours not yet absorbed", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClickAndWait()
        composeRule.onNodeWithText("Close").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theRussianPopupHasTheTitleAndTheCobText() {
        show(HomeIobState.Measured(2.1, IobCurveOrigin.DEFAULT, 24.0))
        composeRule.runOnIdle { assertNotNull(slots?.tiles?.insulinOnClick).invoke() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("IOB и COB").assertIsDisplayed()
        composeRule.onNodeWithText("Углеводы за последние 6 часов", substring = true).assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performClickAndWait() {
        performClick()
        composeRule.waitForIdle()
    }
}
