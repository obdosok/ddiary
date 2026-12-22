package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

// T10.86 (UI spec 0003 section 2a): the search screen and its results layout.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealSearchScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()
    private val library = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))

    private fun viewModel(): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(meal = meals, foodDefaults = library)).apply { onOpened() }

    private fun entryField() = hasSetTextAction() and (hasText(ENTRY) or hasText(ENTRY_MORE) or hasText("por", true))

    private fun openSearch() {
        composeRule.onNode(entryField()).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun type(text: String) {
        composeRule.onNode(hasSetTextAction()).performTextInput(text)
        composeRule.waitForIdle()
        // Robolectric moves the clock of the debounce delay only when told to.
        ShadowLooper.idleMainLooper(DEBOUNCE_MS, TimeUnit.MILLISECONDS)
        composeRule.waitForIdle()
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    /** An empty query lists everything at once, so a row alone does not show that the typed query was applied. */
    private fun awaitResultsFor(vm: ComposerViewModel, query: String) {
        composeRule.waitUntil(TIMEOUT_MS) { vm.state.value.meal.search.resultsQuery == query }
        composeRule.waitForIdle()
    }

    private fun awaitNoText(text: String) {
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun assertFieldFocusedAndDisplayed() {
        composeRule.onNode(hasSetTextAction()).assertIsFocused().assertIsDisplayed()
    }

    @Test
    fun theFieldStaysDisplayedAndFocusedInASmallWindow() {
        meals.seed(pastMeal())
        val vm = viewModel().withOneComponent("Kefir")
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                Column(modifier = Modifier.height(360.dp)) {
                    sheetContent(
                        state = vm.state.collectAsState().value,
                        viewModel = vm,
                        onShowOnChart = null,
                        imeVisible = true,
                    )
                }
            }
        }

        openSearch()
        assertFieldFocusedAndDisplayed()
        type("por")
        assertFieldFocusedAndDisplayed()
        awaitText("Porridge with oats")
        assertFieldFocusedAndDisplayed()
    }

    @Test
    fun theSearchScreenShowsOnlyTheTitleTheFieldAndTheResults() {
        composeRule.showComposerSheet(viewModel().withOneComponent("Kefir"))

        openSearch()

        composeRule.onNodeWithText("New entry").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
        listOf("Insulin", "Now", "ADDED", "Kefir", "Save", "Meal details").forEach {
            composeRule.onAllNodesWithText(it).assertCountEquals(0)
        }
        assertFieldFocusedAndDisplayed()
    }

    @Test
    fun thePreviousResultsStayUntilTheNewOnesArrive() {
        meals.seed(pastMeal())
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        type("por")
        awaitResultsFor(vm, "por")
        val gate = CompletableDeferred<Unit>()
        meals.searchGates["porx"] = gate

        type("x")
        composeRule.waitUntil(TIMEOUT_MS) { "porx" in meals.searchedMeals }
        composeRule.onNodeWithText("Porridge with oats").assertIsDisplayed()

        gate.complete(Unit)
        awaitNoText("Porridge with oats")
    }

    @Test
    fun aFailedLookupClearsTheResults() {
        meals.seed(pastMeal())
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        type("por")
        awaitResultsFor(vm, "por")

        meals.searchFailure = IOException("disk failure")
        type("r")

        awaitNoText("Porridge with oats")
    }

    @Test
    fun aPickFromKeptResultsTakesTheRowThatWasShown() {
        meals.seed(pastMeal())
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        openSearch()
        type("por")
        awaitResultsFor(vm, "por")
        meals.searchGates["porx"] = CompletableDeferred()
        type("x")

        composeRule.onNodeWithText("Porridge with oats").performClick()
        composeRule.waitForIdle()

        assertEquals("Porridge with oats", vm.state.value.meal.description)
        assertEquals(listOf("Oats"), vm.state.value.meal.components.map { it.nameText })
    }

    @Test
    fun aPastMealRowShowsOnlyItsNameAndCarbs() {
        meals.seed(pastMeal())
        composeRule.showComposerSheet(viewModel())
        openSearch()
        type("por")
        awaitText("Porridge with oats")

        composeRule.onNodeWithText("Past meals · repeat").assertIsDisplayed()
        composeRule.onAllNodesWithText("Meal from history", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("carbs unknown").assertCountEquals(0)
    }

    @Test
    fun aMealWithUnknownCarbsKeepsItsSubtitle() {
        meals.seed(storedMeal(text = "Porridge", components = emptyList()))
        composeRule.showComposerSheet(viewModel())
        openSearch()
        type("por")

        awaitText("carbs unknown")
    }

    @Test
    fun aTitleOnlyEditorShowsTheNameRowTheFieldAndSave() {
        val fakes = InsulinFakes()
        val vm = createComposerViewModel(insulin = fakes)
        vm.openMeal(storedMeal(text = "Borscht", components = emptyList()), fakes.meal)
        composeRule.showComposerSheet(vm)

        composeRule.onNodeWithContentDescription("Edit the meal name").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Edit the meal name").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasSetTextAction() and androidx.compose.ui.test.isFocused()).performTextInput(" soup")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(TIMEOUT_MS) { !vm.state.value.isOpen }

        assertEquals("Borscht soup", fakes.meal.updated.single().meal.text)
    }

    private companion object {
        const val ENTRY = "Find or describe a dish"
        const val ENTRY_MORE = "Add more"
        const val TIMEOUT_MS = 5_000L
    }
}
