package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** T04.33 part 4: the parse row of a meal saved without parsing (canvas B4). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerParseSavedUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val analysis = FakeMealAiAnalysis()

    private fun show(components: Boolean): ComposerViewModel {
        val repository = FakeMealRepository()
        val fakes = InsulinFakes(meal = repository).also { it.mealAi = MealAiSupport(FakeAiAccess(), analysis) }
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(
            storedMeal(text = "Pea soup", components = if (components) listOf(thirdsComponent()) else emptyList()),
            repository,
        )
        composeRule.setContent { DdiaryTheme(darkTheme = false) { composerSheet(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    @Test
    fun theEditorOfAMealSavedWithoutParsingOffersOneParseRowAndParsingFillsTheForm() {
        val viewModel = show(components = false)

        composeRule.onAllNodesWithText("Parse \"Pea soup\" with AI").assertCountEquals(1)
        composeRule.onNodeWithText("Parse \"Pea soup\" with AI").assertIsDisplayed()

        composeRule.onNodeWithText("Parse \"Pea soup\" with AI").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Pea soup", analysis.inputs.single().text)
        composeRule.onNodeWithText("ADDED · AI DRAFT — CHECK").assertIsDisplayed()
        composeRule.onAllNodesWithText("Parse \"Pea soup\" with AI").assertCountEquals(0)
        assertEquals(STORED_MEAL_ID, viewModel.state.value.editingRecordId)
    }

    @Test
    fun aParsedMealHasNoParseRow() {
        show(components = true)

        composeRule.onAllNodesWithText("Parse", substring = true).assertCountEquals(0)
    }
}
