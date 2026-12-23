package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.AiAvailability
import com.ddiary.domain.meal.MealComponent
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** T04.45: the refine line's Send button, the refine line in the editor, and the time offset group. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealRefineSendUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val analysis = FakeMealAiAnalysis()
    private val fakes = InsulinFakes().also { it.mealAi = MealAiSupport(FakeAiAccess(AiAvailability.Ready), analysis) }
    private val line = hasSetTextAction() and hasText("Not right?", substring = true)

    private fun showEditor(components: List<MealComponent>): ComposerViewModel {
        val viewModel = createComposerViewModel(insulin = fakes)
        viewModel.openMeal(storedMeal(text = "Egg breakfast", components = components), fakes.meal)
        composeRule.setContent { DdiaryTheme(darkTheme = false) { composerSheet(viewModel) } }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun typeRefinement(text: String) {
        composeRule.openRefine()
        composeRule.onNode(line).performScrollTo().performTextInput(text)
        composeRule.waitForIdle()
    }

    @Test
    fun sendIsOffForAnEmptyLineOnForTextAndSendsATurn() {
        showEditor(listOf(eggs()))

        composeRule.openRefine()
        composeRule.onNodeWithText("Send").performScrollTo().assertIsNotEnabled()
        composeRule.onNode(line).performTextInput("three eggs")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Send").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("three eggs", analysis.inputs.single().clarification)
        composeRule.onNodeWithText("You: \"three eggs\"").assertIsDisplayed()
    }

    @Test
    fun whileATurnRunsSendIsGoneAndAfterThreeTurnsTheLineIsGone() {
        val gate = CompletableDeferred<Unit>()
        analysis.gate = gate
        showEditor(listOf(eggs()))
        typeRefinement("first")
        composeRule.onNodeWithText("Send").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Send").assertCountEquals(0)
        gate.complete(Unit)
        composeRule.waitForIdle()

        repeat(2) {
            typeRefinement("again $it")
            composeRule.onNodeWithText("Send").performClick()
            composeRule.waitForIdle()
        }

        assertEquals(3, analysis.inputs.size)
        composeRule.onAllNodesWithText("Send").assertCountEquals(0)
    }

    @Test
    fun theEditorOfAnAiMealShowsTheRefineLineUnderTheAddedCaption() {
        showEditor(listOf(eggs()))
        composeRule.openRefine()

        composeRule.onNode(line).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ADDED", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithText("ADDED · AI DRAFT — CHECK").assertCountEquals(0)
    }

    @Test
    fun theEditorOfAMealWithoutAiRowsHasNoRefineLine() {
        showEditor(listOf(thirdsComponent()))

        composeRule.onAllNodes(line).assertCountEquals(0)
        composeRule.onAllNodesWithText("Send").assertCountEquals(0)
    }

    @Test
    fun theEditorOffsetButtonsAreOneGroup() {
        showEditor(listOf(thirdsComponent()))

        listOf("\u221230", "\u221210", "+10", "+30").forEach { label ->
            composeRule.onNode(hasText(label) and hasAnyAncestor(hasTestTag(TIME_OFFSETS_TAG))).assertExists()
        }
    }
}
