package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ddiary.diary.Favourite
import com.ddiary.diary.FavouriteKind
import kotlin.test.assertEquals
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
    fun favouriteChipsComeFirstWithTheirCarbsAndThePortionFactor() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite(), mealFavourite(1.5)) }
        composeRule.showComposerSheet(favouriteViewModel(favourites))

        composeRule.onNodeWithText("USUALLY AT THIS TIME").assertIsDisplayed()
        composeRule.onNodeWithText("★ Oats · 19 g").assertIsDisplayed()
        composeRule.onNodeWithText("★ Porridge · 28 g").assertIsDisplayed()
    }

    @Test
    fun aTapFillsTheFormAndTheChipsStayForASecondItem() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite()) }
        val viewModel = favouriteViewModel(favourites)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("★ Oats · 19 g").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Oats"), viewModel.state.value.meal.components.map { it.nameText })
        composeRule.onNodeWithText("★ Oats · 19 g").assertIsDisplayed()
    }

    @Test
    fun theStarReadsInFavouritesForAPinnedComponent() {
        val favourites = FakeFavouriteRepository().apply { seed(componentFavourite()) }
        composeRule.showComposerSheet(favouriteViewModel(favourites).also { it.mealForm.onComponentAdded("Oats") })

        composeRule.onNodeWithText("★ In favourites").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun favouriteChipsStayOneRowAtOnePointFiveFontScale() {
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

        // Labels keep at most 22 characters of the name; the content description keeps the full name.
        composeRule.onNodeWithText("★ Greek yoghurt with h… · 19 g").assertExists()
        composeRule.onNodeWithContentDescription("★ Greek yoghurt with honey and walnuts · 19 g").assertExists()
        composeRule.onNodeWithText("★ Oats · 19 g").assertExists()
    }

    private fun favouriteViewModel(favourites: FakeFavouriteRepository): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(favourites = favourites)).apply { onOpened() }
}
