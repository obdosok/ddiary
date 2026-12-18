package com.ddiary.ui.screen.composer

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealSuggestionsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()
    private val library = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))

    private fun viewModel(logger: FakeLogger = FakeLogger()): ComposerViewModel =
        createComposerViewModel(
            insulin = InsulinFakes(meal = meals, foodDefaults = library),
            logger = logger,
        ).apply { onOpened() }

    private fun typeDescription(text: String) {
        composeRule.onNode(hasSetTextAction() and hasText("What did you eat"))
            .performScrollTo()
            .performTextInput(text)
        composeRule.waitForIdle()
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun aMealRowShowsTheCarbsFromTheRecordAndFillsTheFormOnTap() {
        meals.seed(pastMeal(text = "Porridge with oats", portionFactor = 2.0))
        val vm = viewModel()
        composeRule.showComposerSheet(vm)

        typeDescription("porr")
        awaitText("Meal from history · 0 g carbs, everything as last time")

        composeRule.onNodeWithText("Porridge with oats").assertIsDisplayed()
        composeRule.onNodeWithText("Meal from history · 0 g carbs, everything as last time").performClick()
        composeRule.waitForIdle()

        assertEquals("Porridge with oats", vm.state.value.meal.description)
        assertEquals(2.0, vm.state.value.meal.portionFactor)
        composeRule.onAllNodesWithText("Meal from history", substring = true).assertCountEquals(0)
    }

    @Test
    fun componentRowsShowHistoryAndLibraryLabelsWithPerUnitAndPer100gMacros() {
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })
        composeRule.showComposerSheet(viewModel())

        typeDescription("oa")
        awaitText("Component from history")
        composeRule.onNodeWithText("Component from history · 1 slice (35 g): C 12.3 · P 3.3 · F 1.5")
            .assertIsDisplayed()
    }

    @Test
    fun libraryRowsUseTheLibraryLabelAndGramComponentsShowPer100g() {
        composeRule.showComposerSheet(viewModel())

        typeDescription("ri")
        awaitText("Food library")

        composeRule.onNodeWithText("Food library · per 100 g: C 28 · P 2.7 · F 0.3").assertIsDisplayed()
    }

    @Test
    fun aRowIsAButtonWithItsTitleAndSubtitleReadTogether() {
        composeRule.showComposerSheet(viewModel())

        typeDescription("bre")
        awaitText("Food library")

        val node = composeRule.onNode(hasText("Bread") and hasText("Food library", substring = true))
        node.assertIsDisplayed()
        assertEquals(Role.Button, node.fetchSemanticsNode().config[SemanticsProperties.Role])
    }

    @Test
    @Config(fontScale = 1.5f)
    fun longSuggestionsWrapAtOnePointFiveFontScale() {
        meals.seed(
            pastMeal(text = "Porridge with oats, banana, honey and walnuts for a long breakfast"),
        )
        composeRule.showComposerSheet(viewModel())

        typeDescription("porridge")
        awaitText("Meal from history")

        composeRule.onNodeWithText("Porridge with oats, banana, honey and walnuts for a long breakfast")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Meal from history", substring = true).assertIsDisplayed()
    }

    @Test
    fun theComponentSearchOpensFromTheChipAndPicksAResultOrANewComponent() {
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(historyOats()))) })
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        composeRule.onNodeWithText("Search history and the food library").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("+ Component").performScrollTo().performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Food: bread, banana, rice…")).assertIsDisplayed()
        awaitText("Component from history")
        composeRule.onNodeWithText("Component from history", substring = true).performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Oats"), vm.state.value.meal.components.map { it.nameText })
        composeRule.onNodeWithText("Done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+ Component").performScrollTo().performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Food: bread, banana, rice…")).performTextInput("Kefir")
        awaitText("Add \"Kefir\" as a new component")
        composeRule.onNodeWithText("Add \"Kefir\" as a new component").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Oats", "Kefir"), vm.state.value.meal.components.map { it.nameText })
    }

    @Test
    @Config(fontScale = 1.5f)
    fun theSearchRowsWrapAtOnePointFiveFontScale() {
        composeRule.showComposerSheet(viewModel())

        composeRule.onNodeWithText("+ Component").performScrollTo().performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Food: bread, banana, rice…"))
            .performTextInput("A very long component name for wrapping")
        awaitText("Add \"A very long component name for wrapping\" as a new component")

        composeRule.onNodeWithText("Add \"A very long component name for wrapping\" as a new component")
            .assertIsDisplayed()
    }

    @Test
    fun aMealWithoutCarbsIsNotSuggestedAsZeroGramsAndAReportedOneStillShows() {
        val vm = viewModel()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                mealSuggestionRows(
                    suggestions = MealSuggestionsState(
                        query = "lunch",
                        meals = listOf(
                            importedMeal(text = "Lunch at the canteen", reportedCarbsGrams = null),
                            importedMeal(text = "Lunch at home", reportedCarbsGrams = 45.0),
                        ),
                        components = emptyList(),
                    ),
                    enabled = true,
                    controller = vm.mealForm,
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Lunch at the canteen").assertCountEquals(0)
        composeRule.onNodeWithText("Meal from history · 45 g carbs, everything as last time").assertIsDisplayed()
        composeRule.onAllNodesWithText("0 g carbs", substring = true).assertCountEquals(0)
    }

    @Test
    fun aLibraryComponentTapInTheDescriptionAddsItExpandedWithItsSourceBadge() {
        val riceCakes = historyOats().copy(name = "Rice cakes")
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(riceCakes))) })
        val vm = viewModel()
        composeRule.showComposerSheet(vm)

        typeDescription("ric")
        awaitText("Food library")
        composeRule.onNode(hasText("Rice") and hasText("Food library", substring = true)).performClick()
        composeRule.waitForIdle()

        val meal = vm.state.value.meal
        val draft = meal.components.single()
        assertEquals("Rice", draft.nameText)
        assertEquals(MacroSource.LIBRARY, draft.macroSource)
        assertEquals(draft.key, meal.expandedKey)
        composeRule.onNodeWithText("library").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Food library", substring = true).assertCountEquals(0)
    }

    private fun importedMeal(text: String, reportedCarbsGrams: Double?): MealRecord = MealRecord(
        text = text,
        components = emptyList(),
        reportedCarbsGrams = reportedCarbsGrams,
        // Any non-manual source is an imported meal; imported meals may have no components.
        source = SourceId.LOCAL_COMPANION,
    )

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
