package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealFavouritesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun favouriteChipsShowAmountAndCarbsWithThePortionFactor() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite(), mealFavourite(1.5)) }
        composeRule.showComposerSheet(favouriteViewModel(favourites))

        composeRule.onNodeWithText("Favourites · tap and Save").assertIsDisplayed()
        composeRule.onNodeWithText("★ Oats · 1.5 × slice · 19 g").assertIsDisplayed()
        composeRule.onNodeWithText("★ Porridge · meal · 28 g").assertIsDisplayed()
    }

    @Test
    fun aTapFillsTheFormAndHidesTheChips() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite()) }
        composeRule.showComposerSheet(favouriteViewModel(favourites))

        composeRule.onNodeWithText("★ Oats · 1.5 × slice · 19 g").performClick()

        composeRule.onAllNodesWithText("Favourites · tap and Save").assertCountEquals(0)
        composeRule.onAllNodesWithText("★ Oats · 1.5 × slice · 19 g").assertCountEquals(0)
    }

    @Test
    fun theStarReadsInFavouritesForAPinnedComponent() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite()) }
        composeRule.showComposerSheet(favouriteViewModel(favourites).also { it.mealForm.onComponentAdded("Oats") })

        composeRule.onNodeWithText("★ In favourites").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Collapse").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun favouriteChipsWrapAtOnePointFiveFontScale() {
        val favourites = FakeFavouriteRepository().apply {
            seed(
                componentFavourite(),
                mealFavourite(1.5),
                componentFavourite().copy(name = "Greek yoghurt with honey and walnuts", pinnedAtMs = 3L),
                Favourite(
                    kind = FavouriteKind.MEAL,
                    name = "Two cheese sandwiches with tomato",
                    components = componentFavourite().components,
                    pinnedAtMs = 4L,
                ),
            )
        }
        composeRule.showComposerSheet(favouriteViewModel(favourites))

        composeRule.onNodeWithText("★ Greek yoghurt with honey and walnuts · 1.5 × slice · 19 g").assertIsDisplayed()
        composeRule.onNodeWithText("★ Two cheese sandwiches with tomato · meal · 19 g").assertIsDisplayed()
        composeRule.onNodeWithText("★ Oats · 1.5 × slice · 19 g").assertIsDisplayed()
    }

    private fun favouriteViewModel(favourites: FakeFavouriteRepository): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(favourites = favourites)).apply { onOpened() }
}
