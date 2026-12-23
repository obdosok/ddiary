package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasTestTag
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
        composeRule.onNodeWithText("Find or describe a dish").assertIsDisplayed()
        composeRule.onAllNodesWithText("Save").assertCountEquals(0)
    }

    @Test
    fun anEmptyFormShowsNoTotalsOrDetailsUntilTheFirstComponent() {
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = FakeMealRepository()))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)

        composeRule.onAllNodesWithTag(MEAL_TOTAL_TAG).assertCountEquals(0)
        composeRule.onAllNodesWithText("Meal details").assertCountEquals(0)
        composeRule.addComponentByName("Oats")
        composeRule.runOnIdle { viewModel.mealForm.onComponentCollapsed() }
        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Meal details").assertIsDisplayed()
    }

    @Test
    fun cancelClosesAnEmptyFormAsAPlainButton() {
        val viewModel = composeRule.showComposerSheet()

        composeRule.onNodeWithContentDescription("Cancel").performClick()
        composeRule.waitForIdle()

        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun addingAComponentByNameShowsTheExpandedEditor() {
        val viewModel = composeRule.showComposerSheet()

        composeRule.addComponentByName("Oats")

        val meal = viewModel.state.value.meal
        assertEquals("Oats", meal.components.single().nameText)
        assertNotNull(meal.expandedKey)
        composeRule.onNodeWithText("Done").assertIsDisplayed()
        composeRule.onNodeWithText("Carbs, g").performScrollTo().assertIsDisplayed()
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
        composeRule.onNodeWithText("This component: C 45 g · P 12 g · F 9 g · 309 kcal").assertDoesNotExist()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("45 g carbs").assertIsDisplayed()
        composeRule.onNode(hasText("309") and hasText("kcal")).assertIsDisplayed()
        composeRule.onAllNodesWithText("Total:", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("= C×4", substring = true).assertCountEquals(0)

        viewModel.mealForm.store.updateMeal { it.copy(portionFactor = 1.5) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("×1.5 to the whole meal").assertIsDisplayed()
        composeRule.onNodeWithText("68 g carbs").assertIsDisplayed()
        composeRule.onNode(hasText("464") and hasText("kcal")).assertIsDisplayed()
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
        composeRule.onAllNodes(hasText("Unit") and hasAnyAncestor(isDialog()))[0].assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasText("Your unit")).performTextInput("handful")
        composeRule.onNodeWithText("Use").performClick()
        composeRule.waitForIdle()
        assertNull(viewModel.state.value.meal.unitDialogFor)
        assertEquals("handful", viewModel.state.value.meal.components.single().unit.code)

        composeRule.onNodeWithContentDescription("Nuts: unit handful, change").assertExists()
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("100 × handful", substring = true).assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction() and hasText("100"))
            .performScrollTo()
            .performTextReplacement("1")
        composeRule.typeInto("Carbs, g", "5")
        composeRule.typeInto("Protein, g", "2")
        composeRule.typeInto("Fat, g", "1")
        composeRule.onNodeWithText("Done").performClick()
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
    fun anEmptyFormHasNoSaveUntilTheFirstComponentIsAdded() {
        val repository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = repository))
        viewModel.onOpened()
        composeRule.showComposerSheet(viewModel)

        composeRule.onAllNodesWithText("Save").assertCountEquals(0)
        composeRule.addComponentByName("Oats")
        composeRule.runOnIdle { viewModel.mealForm.onComponentCollapsed() }
        composeRule.onNodeWithText("Save").assertIsDisplayed()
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
        viewModel.mealForm.onDescriptionChanged("Toast")
        composeRule.addComponentByName("Oats")
        composeRule.typeInto("Carbs, g", "50")
        composeRule.typeInto("Protein, g", "20")
        composeRule.typeInto("Fat, g", "10")
        composeRule.onNodeWithText("Done").performClick()

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(5_000) { viewModel.state.value.meal.saveErrorVisible }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Couldn't save. Your entry is still here.").assertIsDisplayed()
        composeRule.onNodeWithText("Toast").performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("370") and hasText("kcal")).assertIsDisplayed()
        assertTrue(repository.inserted.isEmpty())
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun discardDialogAppearsWhenTheMealFormIsDirty() {
        val viewModel = composeRule.showComposerSheet()
        viewModel.mealForm.onDescriptionChanged("Toast")

        composeRule.onNodeWithContentDescription("Cancel").performClick()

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

        composeRule.onNodeWithText("Done").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Enter a number.").assertCountEquals(3)
        composeRule.onAllNodesWithText("Enter a number.")[0]
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        assertTrue(repository.inserted.isEmpty())
        assertNotNull(viewModel.state.value.meal.errors.values.firstOrNull()?.carbs)
    }

    @Test
    fun totalCardStaysPinnedOutsideTheScrollContainer() {
        composeRule.showComposerSheet()
        listOf("One", "Two", "Three", "Four").forEach { name ->
            composeRule.addComponentByName(name)
            composeRule.onNodeWithText("Done").performClick()
            composeRule.waitForIdle()
        }

        composeRule.onNodeWithText("ADDED").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag(MEAL_TOTAL_TAG).assertIsDisplayed()
        composeRule.onNode(hasTestTag(MEAL_TOTAL_TAG) and hasAnyAncestor(hasScrollAction())).assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun crossButtonDescribesAndRemovesItsComponent() {
        val viewModel = composeRule.showComposerSheet()
        composeRule.addComponentByName("Oats")

        composeRule.onNodeWithContentDescription("Remove Oats").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(viewModel.state.value.meal.components.isEmpty())
    }

    @Test
    fun unitDialogShowsAUserUnitCheckedAndPrefilled() {
        composeRule.showComposerSheet()
        composeRule.addComponentByName("Nuts")
        composeRule.onNodeWithContentDescription("Nuts: unit g, change")
            .performScrollTo()
            .performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Your unit")).performTextInput("handful")
        composeRule.onNodeWithText("Use").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Nuts: unit handful, change")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasSetTextAction() and hasText("Your unit")).assertTextContains("handful")
        composeRule.onAllNodes(hasText("handful") and isSelectable()).assertAll(isSelected())
    }

    @Test
    @Config(fontScale = 1.5f)
    fun macroFieldsStackAtOnePointFiveFontScale() {
        assertMacroFieldsStack()
    }

    @Test
    @Config(fontScale = 2.0f)
    fun macroFieldsStackAtTwoFontScale() {
        assertMacroFieldsStack()
    }

    @Test
    @Config(fontScale = 1.5f)
    fun unitDialogUseCanBeScrolledIntoViewAtOnePointFiveFontScale() {
        assertUnitDialogUseScrollable()
    }

    @Test
    @Config(fontScale = 2.0f)
    fun unitDialogUseCanBeScrolledIntoViewAtTwoFontScale() {
        assertUnitDialogUseScrollable()
    }

    private fun assertMacroFieldsStack() {
        composeRule.showComposerSheet()
        composeRule.addComponentByName("Oats")

        composeRule.onNodeWithText("Carbs, g").performScrollTo()
        val carbsTop = composeRule.onNodeWithText("Carbs, g").fetchSemanticsNode().positionInRoot.y
        val proteinTop = composeRule.onNodeWithText("Protein, g").fetchSemanticsNode().positionInRoot.y
        val fatTop = composeRule.onNodeWithText("Fat, g").fetchSemanticsNode().positionInRoot.y
        assertTrue(carbsTop < proteinTop, "carbs=$carbsTop protein=$proteinTop fat=$fatTop")
        assertTrue(proteinTop < fatTop, "carbs=$carbsTop protein=$proteinTop fat=$fatTop")

        listOf("Carbs, g", "Protein, g", "Fat, g").forEach {
            composeRule.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithText("Done").assertIsDisplayed()
    }

    private fun assertUnitDialogUseScrollable() {
        composeRule.showComposerSheet()
        composeRule.addComponentByName("Oats")
        composeRule.onNodeWithContentDescription("Oats: unit g, change")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Use").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aTypedMacroValueIsShownInFullInItsField() {
        composeRule.showComposerSheet()
        composeRule.addComponentByName("Oats")

        composeRule.typeInto("Carbs, g", "15.5")

        composeRule.onNode(hasSetTextAction() and hasContentDescription("Carbs, g"))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText("15.5"))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.addComponentByName(name: String) {
        val field = hasSetTextAction() and (hasText("Find or describe a dish") or hasText("Add more"))
        openMealSearch()
        onNode(field).performTextInput(name)
        waitForIdle()
        onNodeWithText("New food \"$name\"").performScrollTo().performClick()
        waitForIdle()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.typeInto(label: String, value: String) {
        onNode(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))
            .performScrollTo()
            .performTextInput(value)
        waitForIdle()
    }
}
