package com.ddiary.ui.full.cgm

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.domain.SourceId
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DirectCgmHeaderLabelTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cgmDirectGetsTheFactoryLabelAndOtherSourcesGetNone() {
        composeRule.setContent {
            Text(directCgmHeaderSourceLabel(SourceId.CGM_DIRECT, "3 min") ?: "none cgm")
            Text(directCgmHeaderSourceLabel(SourceId.NIGHTSCOUT, "3 min") ?: "none other")
        }
        composeRule.onNodeWithText("Libre 2 · factory · 3 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("none other").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianLabelIsTranslated() {
        composeRule.setContent {
            Text(directCgmHeaderSourceLabel(SourceId.CGM_DIRECT, "3 мин") ?: "")
        }
        composeRule.onNodeWithText("Libre 2 · заводская · 3 мин назад").assertIsDisplayed()
    }

    @Test
    fun calibratedLabelKeepsTheAgeAndOnlyCgmDirectGetsIt() {
        composeRule.setContent {
            Text(directCgmHeaderSourceLabel(SourceId.CGM_DIRECT, "3 min", calibrated = true) ?: "none cgm")
            Text(directCgmHeaderSourceLabel(SourceId.NIGHTSCOUT, "3 min", calibrated = true) ?: "none other")
        }
        composeRule.onNodeWithText("Libre 2 · calibrated · 3 min ago").assertIsDisplayed()
        composeRule.onNodeWithText("none other").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "ru-rRU-w411dp-h891dp")
    fun russianCalibratedLabelIsTranslated() {
        composeRule.setContent {
            Text(directCgmHeaderSourceLabel(SourceId.CGM_DIRECT, "3 мин", calibrated = true) ?: "")
        }
        composeRule.onNodeWithText("Libre 2 · откалибровано · 3 мин назад").assertIsDisplayed()
    }

    @Test
    fun sensorLinkExistsOnlyForCgmDirectAndOpensTheScreen() {
        var opened = 0
        var other: Any? = "unset"
        var link: com.ddiary.ui.extension.HeaderSourceLink? = null
        composeRule.setContent {
            link = directCgmHeaderSourceLink(SourceId.CGM_DIRECT) { opened += 1 }
            other = directCgmHeaderSourceLink(SourceId.NIGHTSCOUT) { opened += 1 }
        }
        composeRule.waitForIdle()
        kotlin.test.assertEquals("Sensor", link?.label)
        kotlin.test.assertNull(other)
        link?.onClick?.invoke()
        kotlin.test.assertEquals(1, opened)
    }
}
