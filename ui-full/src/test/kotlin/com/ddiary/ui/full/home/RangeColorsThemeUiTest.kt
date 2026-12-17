package com.ddiary.ui.full.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RangeColorsThemeUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun darkMaterialSchemeUsesTheDarkRangeColours() {
        var low: Color? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    val colors = rememberRangeColors()
                    SideEffect { low = colors.low }
                }
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFFE5484D), low)
    }
}
