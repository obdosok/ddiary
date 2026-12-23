package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealComponent
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** T10.90: adding and editing a meal are one form (UI specs 0003 section 2a and 0013 "Editor actions"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealOneFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val analysis = FakeMealAiAnalysis()
    private val meals = FakeMealRepository()
    private val fakes = InsulinFakes(meal = meals)

    private fun wireAi() {
        fakes.mealAi = MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis)
    }

    private fun editor(components: List<MealComponent> = listOf(thirdsComponent())): ComposerViewModel {
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(storedMeal(components = components), meals)
        return viewModel
    }

    private fun newMeal(vararg components: MealComponent): ComposerViewModel {
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        components.forEach { viewModel.mealForm.onSearchComponentPicked(it) }
        viewModel.mealForm.onComponentCollapsed()
        return viewModel
    }

    private fun show(viewModel: ComposerViewModel, chart: Boolean = false) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                composerSheet(viewModel, onShowOnChart = if (chart) ({}) else null)
            }
        }
        composeRule.waitForIdle()
    }

    private fun top(node: SemanticsNodeInteraction): Float = node.fetchSemanticsNode().positionInRoot.y

    private fun left(node: SemanticsNodeInteraction): Float = node.fetchSemanticsNode().positionInRoot.x

    @Test
    fun theEditorOrdersTotalTimeAddedDetailsAndActionsWithDeleteBesideSave() {
        show(editor(), chart = true)

        val time = composeRule.onNodeWithText("11:00", substring = true)
        val added = composeRule.onNodeWithText("ADDED")
        val details = composeRule.onNodeWithText("Meal details")
        val repeat = composeRule.onNodeWithText("Repeat")
        assertTrue(top(time) < top(added))
        assertTrue(top(added) < top(details))
        assertTrue(top(details) < top(repeat))
        val delete = composeRule.onNodeWithContentDescription("Delete")
        delete.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        assertTrue(left(delete) < left(composeRule.onNodeWithText("Save")))
    }

    @Test
    fun theEditorShowsEveryActionOnceAndNoOldChips() {
        show(editor(), chart = true)

        listOf("Repeat", "On chart", "Favourite").forEach {
            composeRule.onAllNodesWithText(it).assertCountEquals(1)
            composeRule.onNodeWithText(it).assertHeightIsAtLeast(48.dp)
        }
        composeRule.onAllNodesWithContentDescription("Delete").assertCountEquals(1)
        listOf("Delete", "Repeat meal", "Show on chart", "☆ Add the whole meal to favourites").forEach {
            composeRule.onAllNodesWithText(it).assertCountEquals(0)
        }
    }

    @Test
    fun onChartIsAbsentWhereTheChartCannotBeOpened() {
        show(editor())

        composeRule.onNodeWithText("Repeat").assertExists()
        composeRule.onAllNodesWithText("On chart").assertCountEquals(0)
    }

    @Test
    fun aNewMealHasNoActionRowAndNoBin() {
        show(newMeal(thirdsComponent()), chart = true)

        composeRule.onAllNodesWithText("On chart").assertCountEquals(0)
        composeRule.onAllNodesWithText("Favourite").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("Delete").assertCountEquals(0)
    }

    @Test
    fun theEditorShowsTogetherWithoutARepeatList() {
        meals.seed(basket("a", "Oats", "Milk"))
        meals.seed(basket("b", "Oats", "Milk"))
        show(editor())

        composeRule.onNodeWithText("USUALLY TOGETHER WITH OATS").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("REPEAT").assertCountEquals(0)
    }

    @Test
    fun theEditorWithoutSuggestionsHasNoRepeatList() {
        meals.seed(basket("a", "Jam"))
        show(editor())

        composeRule.onAllNodesWithText("REPEAT").assertCountEquals(0)
    }

    @Test
    fun aNewMealWithAnAiComponentFromHistoryOffersRefine() {
        wireAi()
        show(newMeal(eggs()))

        composeRule.onNodeWithText("Refine with AI").performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.waitForIdle()

        composeRule.onNode(refineInput()).assertIsFocused()
        composeRule.onAllNodesWithText("Refine with AI").assertCountEquals(0)
    }

    @Test
    fun theEditorOfAnAiMealOffersRefineBelowAddMore() {
        wireAi()
        show(editor(listOf(eggs())))

        val refine = composeRule.onNodeWithText("Refine with AI")
        assertTrue(top(composeRule.onNodeWithText("Add more")) < top(refine))
    }

    @Test
    fun refineIsAbsentWithoutAnAiComponent() {
        wireAi()
        show(newMeal(thirdsComponent()))

        composeRule.onAllNodesWithText("Refine with AI").assertCountEquals(0)
    }

    @Test
    fun refineIsAbsentWithoutAiWired() {
        show(newMeal(eggs()))

        composeRule.onAllNodesWithText("Refine with AI").assertCountEquals(0)
    }

    @Test
    fun addMoreOpensTheSearchAndItStaysOpenWithTheFieldFocused() {
        show(newMeal(thirdsComponent()))

        composeRule.openMealSearch()

        composeRule.onNodeWithContentDescription("Back to the meal").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasText("Add more")).assertIsFocused()
    }

    private fun refineInput() = hasSetTextAction() and hasText("Not right?", substring = true)

    private fun basket(id: String, vararg names: String) = storedMeal(
        text = "",
        time = EventTime(epochMs(2026, 12, if (id == "a") 8 else 10, 11, 0), utcOffsetSeconds = 0),
        components = names.map { thirdsComponent().copy(name = it) },
    ).copy(id = id)
}
