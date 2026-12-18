package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
class ComposerMealSearchGroupUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val meals = FakeMealRepository()
    private val library = FakeFoodDefaults(listOf(libraryBread(), libraryRice()))

    private fun viewModel(): ComposerViewModel =
        createComposerViewModel(insulin = InsulinFakes(meal = meals, foodDefaults = library)).apply { onOpened() }

    private fun search(query: String) {
        composeRule.onNodeWithText("+ Component").performScrollTo().performClick()
        composeRule.onNode(hasSetTextAction() and hasText("Food: bread, banana, rice…")).performTextInput(query)
        composeRule.waitUntil(TIMEOUT_MS) {
            composeRule.onAllNodesWithText("FROM THE FOOD LIBRARY").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun theSearchGroupShowsBothSectionsAndTheNewComponentRow() {
        val oatBread = historyOats().copy(name = "Oat bread")
        meals.seed(pastMeal().let { it.copy(meal = it.meal.copy(components = listOf(oatBread))) })
        composeRule.showComposerSheet(viewModel())

        search("bre")

        composeRule.onNodeWithText("COMPONENT").assertIsDisplayed()
        composeRule.onNodeWithText("FROM YOUR HISTORY").assertIsDisplayed()
        composeRule.onNodeWithText("FROM THE FOOD LIBRARY").assertIsDisplayed()
        composeRule.onNodeWithText("Oat bread").assertIsDisplayed()
        composeRule.onNodeWithText("Bread").assertIsDisplayed()
        composeRule.onNodeWithText("New component \"bre\"").assertIsDisplayed()
    }

    @Test
    fun aPickAddsTheComponentAndOpensItsSheet() {
        val vm = viewModel()
        composeRule.showComposerSheet(vm)
        search("bre")

        composeRule.onNodeWithText("Bread").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("Bread"), vm.state.value.meal.components.map { it.nameText })
        assertEquals(vm.state.value.meal.components.single().key, vm.state.value.meal.expandedKey)
        composeRule.onNodeWithText("Done").assertIsDisplayed()
        composeRule.onAllNodesWithText("FROM THE FOOD LIBRARY").assertCountEquals(0)
    }

    @Test
    fun theClearButtonEmptiesTheQuery() {
        composeRule.showComposerSheet(viewModel())
        search("bre")

        composeRule.onNodeWithContentDescription("Clear").performClick()
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("New component", substring = true).assertCountEquals(0)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000L
    }
}
