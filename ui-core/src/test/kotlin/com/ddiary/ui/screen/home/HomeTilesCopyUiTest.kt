package com.ddiary.ui.screen.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
class HomeTilesCopyUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun last24hTileShowsZeroGramsWhenThereAreNoMeals() {
        showTiles(HomeTilesUi(null, null, "0", null, 0))
        composeRule.onNodeWithText("0 g", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun tilesUseTheShortAgeFromOneHour() {
        showTiles(
            HomeTilesUi(
                insulinDoseText = "7",
                insulinAge = HomeAge.HoursMinutes(1, 59),
                insulinLast24hText = "7",
                insulinDosePluralCount = 7,
                insulinLast24hPluralCount = 7,
                meal = HomeMealTileUi("meal", "45", HomeAge.Hours(2)),
            ),
        )
        composeRule.onNodeWithText("1 h 59 m", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("2 h", useUnmergedTree = true).assertIsDisplayed()
    }

    private fun showTiles(tiles: HomeTilesUi) {
        composeRule.setContent { DdiaryTheme(darkTheme = false) { statTileGrid(tiles = tiles) } }
        composeRule.waitForIdle()
    }
}
