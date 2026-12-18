package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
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
class MealFormDetailsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun ComposeContentTestRule.showWith(
        draft: MealComponentDraft?,
        sheetOpen: Boolean = false,
    ): ComposerViewModel {
        val viewModel = showComposerSheet()
        if (draft != null) {
            viewModel.mealForm.store.updateMeal {
                it.copy(components = listOf(draft), expandedKey = draft.key.takeIf { sheetOpen })
            }
        }
        waitForIdle()
        return viewModel
    }

    private fun slice() = mealDraft().copy(
        carbsText = "10",
        proteinText = "2",
        fatText = "1",
        gramsPerUnit = 30.0,
        gramsText = "30",
    ).anchoredNow()

    @Test
    fun theBasisChipSwitchesTheFieldsBetweenPerUnitAndPer100g() {
        val viewModel = composeRule.showWith(slice(), sheetOpen = true)

        composeRule.onNode(hasText("slice") and isSelectable()).performScrollTo().assertIsSelected()
        composeRule.onNodeWithText("100 g").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("100 g").assertIsSelected()
        composeRule.onNode(hasSetTextAction() and hasContentDescription("Carbs, g")).assert(hasText("33.3"))
        assertEquals(10.0, viewModel.state.value.meal.components.single().carbsValue())
    }

    @Test
    fun aUnitWithoutGramsDisablesTheBasisChipAndShowsTheHint() {
        composeRule.showWith(mealDraft().copy(unit = NaturalUnit("handful")), sheetOpen = true)

        composeRule.onNodeWithText("100 g").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Enter the grams above to use per 100 g").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theGramUnitHasNoGramsFieldAndAnEnabledBasisChip() {
        composeRule.showWith(mealDraft().copy(unit = NaturalUnit.G), sheetOpen = true)

        composeRule.onNodeWithText("100 g").performScrollTo().assertIsEnabled()
        composeRule.onAllNodesWithText("1 g =").assertCountEquals(0)
    }

    @Test
    fun sizeChipsAppearOnlyWithLibraryGramsAndRescaleTheMacros() {
        val viewModel = composeRule.showWith(slice().copy(smallGrams = 15.0, largeGrams = 60.0), sheetOpen = true)

        composeRule.onAllNodesWithText("medium").assertCountEquals(0)
        composeRule.onNodeWithText("large").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("large").assertIsSelected()
        composeRule.onNodeWithText("small").assertIsNotSelected()
        assertEquals(20.0, viewModel.state.value.meal.components.single().carbsValue())
    }

    @Test
    fun libraryGramsShowSizeChipsInsteadOfTheGramsField() {
        composeRule.showWith(slice().copy(smallGrams = 15.0, largeGrams = 60.0), sheetOpen = true)

        composeRule.onNodeWithText("small").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodes(hasSetTextAction() and hasContentDescription("1 slice =")).assertCountEquals(0)
    }

    @Test
    fun withoutLibraryGramsTheGramsFieldReplacesTheSizeChips() {
        composeRule.showWith(slice(), sheetOpen = true)

        composeRule.onNode(hasSetTextAction() and hasContentDescription("1 slice ="))
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onAllNodesWithText("small").assertCountEquals(0)
        composeRule.onAllNodesWithText("large").assertCountEquals(0)
    }

    @Test
    fun noSizeChipsWithoutLibraryGramsAndTypingGramsShowsAnError() {
        composeRule.showWith(slice(), sheetOpen = true)

        composeRule.onAllNodesWithText("Size:").assertCountEquals(0)
        composeRule.onNode(hasSetTextAction() and hasContentDescription("1 slice ="))
            .performScrollTo()
            .performTextInput("x")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Enter a number.").assertExists()
    }

    @Test
    fun textureChipsAnnounceSelectionAndASecondTapClears() {
        val viewModel = composeRule.showWith(slice(), sheetOpen = true)

        composeRule.onNodeWithText("soft").performScrollTo().assertIsNotSelected().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("soft").assertIsSelected()
        composeRule.onNodeWithText("soft").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("soft").assertIsNotSelected()
        assertEquals(null, viewModel.state.value.meal.components.single().texture)
    }

    @Test
    fun badgesAreTextInTheEditorAndTheCollapsedMetaLine() {
        val draft = slice().copy(texture = MealTexture.SOFT, macroSource = MacroSource.LIBRARY, isDish = true)
        composeRule.showWith(draft, sheetOpen = true)

        composeRule.onNodeWithText("library · dish").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 × slice (30 g) · soft · library · dish").assertIsDisplayed()
    }

    @Test
    fun mealDetailsExpandsAndTheStepperDurationAndSummaryFollow() {
        val viewModel = composeRule.showWith(mealDraft())
        composeRule.onNodeWithText("portion ×1", substring = true).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Meal details").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("More portions").performScrollTo().performClick()
        composeRule.onNodeWithText("~30 min").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("×1.5").assertIsDisplayed()
        composeRule.onNodeWithText("~30 min").assertIsSelected()
        composeRule.onNodeWithText("portion ×1.5 · over ~30 min", substring = true).assertIsDisplayed()
        assertEquals(MealDuration.ABOUT_30, viewModel.state.value.meal.duration)
        composeRule.onNodeWithText("~30 min").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("~30 min").assertIsNotSelected()
        composeRule.onNodeWithText("portion ×1.5", substring = true).assertIsDisplayed()
    }

    @Test
    fun theDetailsRowExpandsAndCollapsesInPlace() {
        composeRule.showWith(mealDraft())

        composeRule.onAllNodesWithText("How long you ate").assertCountEquals(0)
        composeRule.onNodeWithText("Meal details").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("How long you ate").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More portions").assertIsDisplayed()

        composeRule.onNodeWithText("Meal details").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("How long you ate").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("More portions").assertCountEquals(0)
    }

    @Test
    fun theSliderCoversTheDocumentedRangeAndTheTotalsBarShowsTheFactor() {
        val viewModel = composeRule.showWith(slice())
        viewModel.mealForm.store.updateMeal { it.copy(detailsExpanded = true) }
        composeRule.waitForIdle()

        val slider = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performScrollTo()
        val info = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0.25f..3f, info.range)
        assertEquals(10, info.steps)
        slider.assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ContentDescription,
                listOf("Portions of the whole meal: ×2 two same meals, ×0.75 three quarters eaten"),
            ),
        )
        viewModel.mealForm.onPortionFactorChanged(1.5)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("×1.5 to the whole meal", substring = true).assertIsDisplayed()
    }

    @Test
    fun theOpenDetailsShowTheSliderBesideTheStepper() {
        val viewModel = composeRule.showWith(slice())
        viewModel.mealForm.store.updateMeal { it.copy(detailsExpanded = true) }
        composeRule.waitForIdle()

        val slider = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performScrollTo().assertIsDisplayed()
        val width = slider.fetchSemanticsNode().size.width
        assertTrue(width > 0, "slider track has width $width")
        composeRule.onNodeWithContentDescription("More portions").assertIsDisplayed()
    }

    @Test
    fun theSliderSetProgressSnapsToTheQuarterStepAndReachesTheTotals() {
        val viewModel = composeRule.showWith(slice())
        viewModel.mealForm.store.updateMeal { it.copy(detailsExpanded = true) }
        composeRule.waitForIdle()

        val slider = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
            .performScrollTo()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1.6f) }
        composeRule.waitForIdle()

        assertEquals(1.5, viewModel.state.value.meal.portionFactor)
        composeRule.onNodeWithText("×1.5 to the whole meal", substring = true).assertIsDisplayed()

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(9f) }
        composeRule.waitForIdle()

        assertEquals(3.0, viewModel.state.value.meal.portionFactor)
        composeRule.onNodeWithText("×3 to the whole meal", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun detailsAndChipsKeepTouchTargetsAtOnePointFiveFontScale() {
        composeRule.showWith(slice().copy(smallGrams = 15.0, largeGrams = 60.0))
        viewModelDetailsOpen()

        composeRule.onNodeWithText("~15 min").performScrollTo().assertIsDisplayed().assertTouchBoundsAtLeast()
        composeRule.onNodeWithContentDescription("More portions").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    private fun viewModelDetailsOpen() {
        composeRule.onNodeWithText("Meal details").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("How long you ate").fetchSemanticsNodes().isNotEmpty())
    }
}
