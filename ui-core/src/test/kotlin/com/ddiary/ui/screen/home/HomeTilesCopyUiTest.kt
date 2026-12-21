package com.ddiary.ui.screen.home

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ddiary.ui.extension.ChartSlots
import com.ddiary.ui.extension.HomeTileLine
import com.ddiary.ui.extension.HomeTileSlots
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

    @Test
    fun withTheDefaultSlotsTheInsulinTileHasNoModelLineAndNoTap() {
        showTiles(
            HomeTilesUi("7", HomeAge.Minutes(5), "7", 7, 7, meal = HomeMealTileUi("m1", "45", HomeAge.Minutes(9))),
        )
        composeRule.onNodeWithText("IOB", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("COB", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onAllNodes(hasClickAction()).assertCountEquals(1) // only the meal tile opens the meal
    }

    @Test
    fun aSlotLineAndTapShowOnTheInsulinTileAndTheFoodTileTapStillOpensTheMeal() {
        var opened: String? = null
        var tapped = false
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                statTileGrid(
                    tiles = HomeTilesUi(
                        "7", HomeAge.Minutes(5), "7", 7, 7, meal = HomeMealTileUi("m1", "45", HomeAge.Minutes(9)),
                    ),
                    onMealClick = { opened = it },
                    slots = ChartSlots().withTiles(
                        HomeTileSlots(
                            insulinLine = HomeTileLine("Extra 1", "extra one"),
                            insulinOnClick = { tapped = true },
                        ),
                    ),
                )
            }
        }
        composeRule.onNodeWithText("Extra 1", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Insulin, 7 units, 5 minutes ago, extra one").performClick()
        composeRule.onNodeWithText("Meal", useUnmergedTree = true).performClick()
        kotlin.test.assertTrue(tapped)
        kotlin.test.assertEquals("m1", opened)
    }

    private fun showTiles(tiles: HomeTilesUi) {
        composeRule.setContent { DdiaryTheme(darkTheme = false) { statTileGrid(tiles = tiles) } }
        composeRule.waitForIdle()
    }
}
