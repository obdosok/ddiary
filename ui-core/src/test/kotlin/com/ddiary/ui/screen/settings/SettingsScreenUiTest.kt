package com.ddiary.ui.screen.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun showsBothUnitOptionsWithTheStoredOneSelected() {
        showSettings(SettingsUiState(displayUnit = DisplayUnit.MMOL_L))
        composeRule.onNodeWithText("mmol/L").assertIsDisplayed().assertIsSelected()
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
    fun headingsAreSemanticAndRowsHaveATouchTarget() {
        showSettings()
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        composeRule.onNodeWithText("Settings").assert(heading)
        composeRule.onNodeWithText("General").assert(heading)
        composeRule.onNodeWithText("Other").assert(heading)
        composeRule.onNodeWithText("Insulins").assertDoesNotExist()
        composeRule.onNodeWithText("English").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("About ddiary")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theErrorBannerShowsWhenTheSaveFails() {
        showSettings(SettingsUiState(saveError = true))
        composeRule.onNodeWithText("Couldn't save the setting.").assertIsDisplayed()
    }

    @Test
    fun theLanguageRowIsClickableWhenTheAppLanguageIsKnown() {
        var clicks = 0
        showSettings(language = SettingsLanguage("English"), onLanguageClick = { clicks += 1 })
        composeRule.onNodeWithText("English")
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1, clicks)
    }

    @Test
    fun belowAndroid13TheLanguageRowShowsThePhoneLanguageAndIsNotClickable() {
        showSettings(language = null)
        composeRule.onNodeWithText("Uses the phone language")
            .assertIsDisplayed()
            .assertHasNoClickAction()
    }

    @Test
    fun aboutOpensAndBackReturnsToTheSettingsList() {
        showSettings()
        composeRule.onNodeWithText("About ddiary").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("ddiary").assertIsDisplayed()
        composeRule.onNodeWithText("0.1.0").assertIsDisplayed()
        composeRule.onNodeWithText("Not a medical device.").assertIsDisplayed()
        composeRule.onNodeWithText("General").assertDoesNotExist()

        composeRule.activity.onBackPressedDispatcher.onBackPressed()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("General").assertIsDisplayed()
        composeRule.onNodeWithText("Not a medical device.").assertDoesNotExist()
    }

    @Test
    fun theLanguageValueWrapsUnderTheLabelAtLargeFontScale() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                DdiaryTheme(darkTheme = false) {
                    settingsHost(
                        state = SettingsUiState(),
                        actions = SettingsActions(
                            onDisplayUnitSelected = {},
                            onLanguageClick = {},
                        ),
                        language = null,
                        about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                        contentPadding = PaddingValues(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val label = composeRule.onNodeWithText("Language", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val value = composeRule.onNodeWithText("Uses the phone language", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(value.top >= label.bottom, "value $value should wrap under label $label")
    }

    private fun showSettings(
        state: SettingsUiState = SettingsUiState(),
        language: SettingsLanguage? = SettingsLanguage("English"),
        onDisplayUnitSelected: (DisplayUnit) -> Unit = {},
        onLanguageClick: () -> Unit = {},
    ) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                settingsHost(
                    state = state,
                    actions = SettingsActions(
                        onDisplayUnitSelected = onDisplayUnitSelected,
                        onLanguageClick = onLanguageClick,
                    ),
                    language = language,
                    about = SettingsAbout(appName = "ddiary", versionText = "0.1.0"),
                    contentPadding = PaddingValues(),
                )
            }
        }
        composeRule.waitForIdle()
    }
}
