package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theMealTabIsTheDefaultAndShowsTheForm() {
        composeRule.showComposerSheet()

        composeRule.onNodeWithText("Meal").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithText("What did you eat").assertIsDisplayed()
        composeRule.onNodeWithText("Components · tap for details").assertIsDisplayed()
        composeRule.onNodeWithText("+ Component").assertIsDisplayed()
        composeRule.onNodeWithText("Total: C 0 g · P 0 g · F 0 g · 0 kcal = C×4 + P×4 + F×9")
            .assertIsDisplayed()
    }

    @Test
    fun addingAComponentByNameShowsTheExpandedEditor() {
        val viewModel = composeRule.showComposerSheet()

        composeRule.addComponentByName("Oats")

        val meal = viewModel.state.value.meal
        assertEquals("Oats", meal.components.single().nameText)
        assertNotNull(meal.expandedKey)
        composeRule.onNodeWithText("Collapse").assertIsDisplayed()
        composeRule.onNodeWithText("Carbs, g").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Oats: more").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Oats: less").assertIsDisplayed()
    }

    @Test
    fun typingMacrosUpdatesTheTotalsBarIncludingTheWholeMealFactor() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.addComponentByName("Oats")
        composeRule.onNodeWithContentDescription("Oats: unit g, change")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("slice").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction() and hasText("100"))
            .performScrollTo()
            .performTextReplacement("1")
        composeRule.waitForIdle()

        composeRule.typeInto("Carbs, g", "45")
        composeRule.typeInto("Protein, g", "12")
        composeRule.typeInto("Fat, g", "9")
        composeRule.onNodeWithText("Total: C 45 g · P 12 g · F 9 g · 309 kcal = C×4 + P×4 + F×9")
            .performScrollTo()
            .assertIsDisplayed()

        viewModel.mealForm.store.updateMeal { it.copy(portionFactor = 1.5) }
        composeRule.waitForIdle()

        val expected = "×1.5 to the whole meal · " +
            "Total: C 68 g · P 18 g · F 14 g · 464 kcal = C×4 + P×4 + F×9"
        composeRule.onNodeWithText(expected).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aUserUnitFromTheDialogShowsOnTheRowAndReachesTheSavedMeal() {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)
        composeRule.addComponentByName("Nuts")

        composeRule.onNodeWithContentDescription("Nuts: unit g, change")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithText("Unit").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasText("Your unit")).performTextInput("handful")
        composeRule.onNodeWithText("Use").performClick()
        composeRule.waitForIdle()
        assertNull(viewModel.state.value.meal.unitDialogFor)
        assertEquals("handful", viewModel.state.value.meal.components.single().unit.code)

        composeRule.onNodeWithContentDescription("Nuts: unit handful, change").assertExists()
        composeRule.onNodeWithText("Collapse").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("100 × handful").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction() and hasText("100"))
            .performScrollTo()
            .performTextReplacement("1")
        composeRule.typeInto("Carbs, g", "5")
        composeRule.typeInto("Protein, g", "2")
        composeRule.typeInto("Fat, g", "1")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { repository.inserted.isNotEmpty() }

        val saved = repository.inserted.single().meal.components.single()
        assertEquals(NaturalUnit.fromCode("handful"), saved.naturalUnit)
        assertEquals("handful", saved.naturalUnit.code)
        assertEquals(1.0, saved.unitCount)
        assertEquals(5.0, saved.macrosPerUnit.carbsGrams)
        assertEquals(2.0, saved.macrosPerUnit.proteinGrams)
        assertEquals(1.0, saved.macrosPerUnit.fatGrams)
    }

    @Test
    fun saveWithNoComponentsShowsTheErrorAndSendsNothing() {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Add at least one component.").assertIsDisplayed()
        assertTrue(repository.inserted.isEmpty())
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun aSaveFailureShowsTheBannerAndKeepsTheEnteredValues() {
        val repository = FakeMealRepository()
        repository.insertFailure = IllegalStateException("storage failed")
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)
        composeRule.typeInto("What did you eat", "Toast")
        composeRule.addComponentByName("Oats")
        composeRule.typeInto("Carbs, g", "0.5")
        composeRule.typeInto("Protein, g", "0.2")
        composeRule.typeInto("Fat, g", "0.1")

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { viewModel.state.value.meal.saveErrorVisible }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Couldn't save. Your entry is still here.").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasText("What did you eat"))
            .assertTextContains("Toast")
        composeRule.onNodeWithText("Total: C 50 g · P 20 g · F 10 g · 370 kcal = C×4 + P×4 + F×9")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(repository.inserted.isEmpty())
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun discardDialogAppearsWhenTheMealFormIsDirty() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.typeInto("What did you eat", "Toast")

        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun stepperButtonsHaveContentDescriptionsAndTouchTargets() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.addComponentByName("Rye bread")

        val less = composeRule.onNodeWithContentDescription("Rye bread: less")
        val more = composeRule.onNodeWithContentDescription("Rye bread: more")
        less.assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        more.assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        more.performClick()
        composeRule.waitForIdle()
        assertEquals("110", viewModel.state.value.meal.components.single().countText)
        less.performClick()
        composeRule.waitForIdle()
        assertEquals("100", viewModel.state.value.meal.components.single().countText)
    }

    @Test
    fun inlineValidationErrorsAreTextInALiveRegion() {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)
        composeRule.addComponentByName("Oats")

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Enter a number.").assertCountEquals(3)
        composeRule.onAllNodesWithText("Enter a number.")[0]
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        assertTrue(repository.inserted.isEmpty())
        assertNotNull(viewModel.state.value.meal.errors.values.firstOrNull()?.carbs)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.addComponentByName(name: String) {
        onNode(hasSetTextAction() and hasText("Component name"))
            .performScrollTo()
            .performTextInput(name)
        onNodeWithText("+ Component").performScrollTo().performClick()
        waitForIdle()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.typeInto(label: String, value: String) {
        onNode(hasSetTextAction() and hasText(label))
            .performScrollTo()
            .performTextInput(value)
        waitForIdle()
    }
}
