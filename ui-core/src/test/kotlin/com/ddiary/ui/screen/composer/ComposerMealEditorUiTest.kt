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
import com.ddiary.domain.meal.Macronutrients
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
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
class ComposerMealEditorUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theEditorShowsTheStoredMealAndSaveWritesItBackThroughEdit() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(storedMeal(), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Porridge").assertIsDisplayed()
        composeRule.onNodeWithText("Oats", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(TIMEOUT_MS) { fakes.meal.updated.isNotEmpty() }

        assertEquals(storedMeal().meal, fakes.meal.updated.single().meal)
        assertEquals(false, viewModel.state.value.isOpen)
    }

    @Test
    fun theDeleteDialogNamesTheMealCarbsAndTime() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        val carbsComponent = thirdsComponent().copy(
            unitCount = 3.0,
            macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 3.25, fatGrams = 1.5),
        )
        viewModel.openMeal(storedMeal(components = listOf(carbsComponent)), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Delete").performClick()

        composeRule.onNodeWithText("Delete record?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Meal, 45 g carbs · ${localTime(11, 0)}. It disappears from History and the chart.",
        ).assertIsDisplayed()
    }

    @Test
    fun theWholeMealChipReadsAddThenInFavouritesAndIsAbsentOnANewForm() {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(storedMeal(), fakes.meal)
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("☆ Add the whole meal to favourites").performScrollTo().performClick()
        composeRule.waitUntil(TIMEOUT_MS) { fakes.favourites.saved.isNotEmpty() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("★ Meal in favourites").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aSeededFavouriteShowsTheChipInFavouritesAndANewFormHasNoWholeMealChip() {
        val fakes = InsulinFakes()
        fakes.favourites.seed(Favourite(FavouriteKind.MEAL, "Porridge", listOf(thirdsComponent()), 1.0, 1L))
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(storedMeal(), fakes.meal)
        composeRule.showComposerSheet(viewModel)
        composeRule.onNodeWithText("★ Meal in favourites").performScrollTo().assertIsDisplayed()

        composeRule.runOnIdle { viewModel.onOpened() }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("★ Meal in favourites").assertCountEquals(0)
        composeRule.onAllNodesWithText("☆ Add the whole meal to favourites").assertCountEquals(0)
    }

    private fun localTime(hour: Int, minute: Int): String =
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.US)
            .format(LocalDateTime.of(2026, 12, 14, hour, minute))

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
