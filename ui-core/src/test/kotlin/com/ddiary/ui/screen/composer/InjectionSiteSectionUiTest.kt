package com.ddiary.ui.screen.composer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InjectionSiteSectionUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun everySiteChipIsDisplayedAtATwoTimesFontScale() {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                    injectionSiteSection(
                        state = InsulinFormUiState(),
                        onSiteSelected = {},
                        onSideClicked = {},
                    )
                }
            }
        }

        listOf("Abdomen", "Thigh", "Arm", "Not set").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
    }
}
