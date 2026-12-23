package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerImportedMealUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsTextReportedValuesWithDashForUnreportedAndTheSourceWithoutFormControls() {
        val opened = open()

        composeRule.onNodeWithText("Beet soup").assertIsDisplayed()
        composeRule.onNodeWithText("C 41 g · P 12.5 g · F — g").assertIsDisplayed()
        composeRule.onNodeWithText("From Companion").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete").assertIsDisplayed()
        composeRule.onNodeWithText("On chart").assertIsDisplayed()
        composeRule.onNodeWithText("Repeat").assertIsDisplayed()
        listOf("Save", "Find or describe a dish", "−10", "+10", "Favourite")
            .forEach { composeRule.onNodeWithText(it).assertDoesNotExist() }
        assertNull(opened.meal.updated.firstOrNull())
    }

    @Test
    fun anImportedMealWithoutCarbsShowsCarbsNotSetNeverZeroGrams() {
        open(importedMeal(carbs = null, protein = null))

        composeRule.onNodeWithText("Carbs not set").assertIsDisplayed()
        composeRule.onNodeWithText("0 g", substring = true).assertDoesNotExist()
    }

    @Test
    fun theViewHasTheEditTitleAndNoTabs() {
        open()

        composeRule.onNodeWithText("Edit").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Cancel").assertIsDisplayed()
        composeRule.onNodeWithText("Glucose").assertDoesNotExist()
    }

    @Test
    fun deleteDialogAddsTheCompanionSentenceAndConfirmDeletes() {
        val opened = open()

        composeRule.onNodeWithContentDescription("Delete").performClick()

        composeRule.onNodeWithText("It came from the companion app and won't come back on the next sync.")
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("Delete").onLast().performClick()
        composeRule.waitUntil(5_000L) { opened.meal.softDeleted.isNotEmpty() }
        assertEquals(listOf(IMPORTED_MEAL_ID), opened.meal.softDeleted)
    }

    @Test
    fun showOnChartPassesTheStoredTime() {
        val time = EventTime(epochMs(2026, 12, 14, 12, 30), utcOffsetSeconds = 0)
        var shown: EventTime? = null
        val viewModel = open(importedMeal(time = time), onShowOnChart = { shown = it }).viewModel

        composeRule.onNodeWithText("On chart").performClick()
        composeRule.waitForIdle()

        assertEquals(time, shown)
        assertEquals(false, viewModel.state.value.isOpen)
    }

    @Test
    @Config(fontScale = 1.5f)
    fun readsAtFontScale15() {
        open()

        composeRule.onNodeWithText("C 41 g · P 12.5 g · F — g").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Delete").assertIsDisplayed()
        composeRule.onNodeWithText("On chart").assertIsDisplayed()
    }

    @Test
    fun anImportedMealWithoutCarbsButWithFatShowsCarbsNotSetAndDashesForUnreportedMacros() {
        open(importedMeal(carbs = null, protein = null, fat = 3.0))

        composeRule.onNodeWithText("Carbs not set").assertIsDisplayed()
        composeRule.onNodeWithText("C — g · P — g · F 3 g").assertIsDisplayed()
        composeRule.onNodeWithText("0 g", substring = true).assertDoesNotExist()
    }

    @Test
    fun anImportedMealWithNoReportedMacrosShowsOnlyCarbsNotSet() {
        open(importedMeal(carbs = null, protein = null, fat = null))

        composeRule.onNodeWithText("Carbs not set").assertIsDisplayed()
        composeRule.onNodeWithText("C — g", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("—", substring = true).assertDoesNotExist()
    }

    @Test
    fun theSourceLineIsOmittedForAnySourceOtherThanTheCompanion() {
        val other = importedMeal().let { it.copy(meal = it.meal.copy(source = SourceId("pen_raw_id"))) }
        open(other)

        composeRule.onNodeWithText("From ", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("pen_raw_id", substring = true).assertDoesNotExist()
    }

    @Test
    fun deleteDialogForAMealWithoutCarbsNamesTheMealWithoutZeroGrams() {
        open(importedMeal(carbs = null, protein = null))

        composeRule.onNodeWithContentDescription("Delete").performClick()

        composeRule.onNodeWithText("Delete record?").assertIsDisplayed()
        composeRule.onNodeWithText("Meal · ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("0 g", substring = true).assertDoesNotExist()
    }

    @Test
    @Config(fontScale = 2f)
    fun aVeryLongTextKeepsDeleteAndShowOnChartReachable() {
        val time = EventTime(epochMs(2026, 12, 14, 12, 30), utcOffsetSeconds = 0)
        var shown: EventTime? = null
        open(importedMeal(text = "Long companion text ".repeat(300), time = time), onShowOnChart = { shown = it })

        composeRule.onNodeWithContentDescription("Delete").assertIsDisplayed()
        composeRule.onNodeWithText("On chart").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(time, shown)
    }

    private class Opened(val viewModel: ComposerViewModel, val meal: FakeMealRepository)

    private fun open(
        meal: com.ddiary.diary.MealReading = importedMeal(),
        onShowOnChart: ((EventTime) -> Unit)? = null,
    ): Opened {
        val fakes = InsulinFakes()
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(meal, fakes.meal)
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { composerSheet(viewModel, onShowOnChart = onShowOnChart ?: {}) }
        }
        composeRule.waitForIdle()
        return Opened(viewModel, fakes.meal)
    }
}
