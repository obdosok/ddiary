package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// T04.60: the sugars field, the component row part and the Meal details summary, in en and ru.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealFormSugarsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun ComposeContentTestRule.showWith(draft: MealComponentDraft, sheetOpen: Boolean) {
        val viewModel = showComposerSheet()
        viewModel.mealForm.store.updateMeal {
            it.copy(components = listOf(draft), expandedKey = draft.key.takeIf { sheetOpen })
        }
        waitForIdle()
    }

    private fun slice(sugars: String) = mealDraft().copy(
        carbsText = "10",
        proteinText = "2",
        fatText = "1",
        sugarsText = sugars,
        gramsPerUnit = 30.0,
        gramsText = "30",
    ).anchoredNow()

    @Test
    fun theRowShowsTheComponentSugarsInWholeGrams() {
        composeRule.showWith(slice("3"), sheetOpen = false)

        composeRule.onNodeWithText("1 × slice (30 g) · P 2 · F 1 · sugars 3 g · manual").assertIsDisplayed()
    }

    @Test
    fun anUnknownShareAddsNothingToTheRowOrTheSummary() {
        composeRule.showWith(slice(""), sheetOpen = false)

        composeRule.onAllNodesWithText("sugars", substring = true).assertCountEquals(0)
    }

    @Test
    fun theDetailsSummaryCountsComponentsWithKnownSugars() {
        composeRule.showWith(slice("3"), sheetOpen = false)

        composeRule.onNode(hasText("sugars on 1 of 1", substring = true)).assertIsDisplayed()
    }

    @Test
    fun theSheetFieldShowsAnErrorAfterSaveWhenSugarsExceedCarbs() {
        composeRule.showWith(slice(""), sheetOpen = true)

        composeRule.onNode(hasSetTextAction() and hasContentDescription("Of which sugars"))
            .performScrollTo()
            .performTextInput("11")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sugars cannot exceed carbs").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theRowAndTheSummaryAreRussian() {
        composeRule.showWith(slice("3"), sheetOpen = false)

        composeRule.onNode(hasText("сахара 3 г", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasText("сахара у 1 из 1", substring = true)).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ru-rRU-w411dp-h891dp")
    fun theSheetFieldAndItsErrorAreRussian() {
        composeRule.showWith(slice("11"), sheetOpen = true)

        composeRule.onNodeWithContentDescription("в т.ч. сахара").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Готово").performClick()
        composeRule.onNodeWithText("Сохранить").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Сахаров не может быть больше углеводов").assertIsDisplayed()
    }
}
