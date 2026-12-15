package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsBothUnitOptionsWithTheStoredOneSelectedAndSemanticHeadings() {
        showSettings(SettingsUiState(displayUnit = DisplayUnit.MMOL_L))
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        composeRule.onNodeWithText("Settings").assert(heading)
        composeRule.onNodeWithText("General").assert(heading)
        composeRule.onNodeWithText("Insulins").assertDoesNotExist()
        composeRule.onNodeWithText("mmol/L")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("mg/dL").assertIsDisplayed().assertIsNotSelected()
    }

    @Test
    fun tappingMmolCallsTheAction() {
        var selected: DisplayUnit? = null
        showSettings(onDisplayUnitSelected = { selected = it })
        composeRule.onNodeWithText("mmol/L").performClick()
        composeRule.waitForIdle()
        assertEquals(DisplayUnit.MMOL_L, selected)
    }

    @Test
    fun theErrorBannerShowsWhenTheSaveFails() {
        showSettings(SettingsUiState(saveError = true))
        composeRule.onNodeWithText("Couldn't save the setting.")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun theUnitsControlWrapsUnderTheLabelAtLargeFontScale() {
        showSettings(fontScale = 2f)
        val label = composeRule.onNodeWithText("Glucose units", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val value = composeRule.onNodeWithText("mmol/L", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(value.top >= label.bottom, "value $value should wrap under label $label")
    }

    private fun showSettings(
        state: SettingsUiState = SettingsUiState(),
        onDisplayUnitSelected: (DisplayUnit) -> Unit = {},
        fontScale: Float? = null,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            val provided = if (fontScale == null) density else Density(density.density, fontScale)
            CompositionLocalProvider(LocalDensity provides provided) {
                DdiaryTheme(darkTheme = false) {
                    settingsScreen(
                        state = state,
                        actions = SettingsActions(onDisplayUnitSelected = onDisplayUnitSelected),
                        route = SettingsRoute.LIST,
                        onRouteChange = {},
                        contentPadding = PaddingValues(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }
}
