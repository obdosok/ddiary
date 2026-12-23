package com.ddiary.ui.screen.composer

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.AiAvailability
import com.ddiary.mealai.MealAiError
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ComposerMealAiUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val access = FakeAiAccess()
    private val analysis = FakeMealAiAnalysis()
    private var openedSettings = 0

    private fun show(): ComposerViewModel {
        val fakes = InsulinFakes().also { it.mealAi = MealAiSupport(access, analysis) }
        val viewModel = createComposerViewModel(insulin = fakes).apply { onOpened() }
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) { composerSheet(viewModel, onOpenAiSettings = { openedSettings += 1 }) }
        }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun typeQuery(text: String = "two boiled eggs") {
        val field = hasSetTextAction() and hasText("Find or describe a dish")
        composeRule.onNode(field).performScrollTo().performClick()
        composeRule.onNode(field).performTextInput(text)
        composeRule.waitForIdle()
    }

    private fun tapParse() {
        composeRule.onNodeWithText("Parse \"two boiled eggs\" with AI").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun theParseRowComesFirstAndTheResultShowsTheDraftBlockWithEstimateMarks() {
        show()
        typeQuery()
        composeRule.onNodeWithText("Parse \"two boiled eggs\" with AI").assertIsDisplayed()

        tapParse()

        composeRule.onNodeWithText("ADDED · AI DRAFT — CHECK").assertIsDisplayed()
        composeRule.onNodeWithText("Checked, save").assertIsEnabled()
        composeRule.onAllNodesWithText("~1 g", substring = true).assertCountEquals(2)
        composeRule.onNodeWithText("(50 g) · P", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText(" · AI", substring = true).assertCountEquals(3)
        composeRule.onNodeWithText("carbs · AI estimate").assertIsDisplayed()
        // Carbs, protein, fat and kcal of an estimate each carry "~".
        listOf("protein", "fat", "kcal").forEach {
            composeRule.onNode(hasText("~", substring = true) and hasText(it)).assertIsDisplayed()
        }
    }

    @Test
    fun whileTheRequestRunsSaveIsOffAndCancelParsingIsOffered() {
        analysis.gate = CompletableDeferred()
        val viewModel = show()
        typeQuery()

        tapParse()

        composeRule.onNodeWithText("AI is parsing \"two boiled eggs\"").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel parsing").performClick()
        composeRule.waitForIdle()
        assertEquals(false, viewModel.state.value.meal.ai.inFlight)
        composeRule.onAllNodesWithText("Cancel parsing").assertCountEquals(0)
    }

    @Test
    fun anErrorShowsItsBannerWithTheProviderAndKeepsTheField() {
        analysis.responder = { failed(MealAiError.TransportFailure(401, "key")) }
        show()
        typeQuery()

        tapParse()

        composeRule.onNodeWithText("Provider refused the key. Check it in Settings.").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasText("two boiled eggs")).assertIsDisplayed()
    }

    @Test
    fun notSetUpAsksToSetUpAndOpenSettingsLeavesForTheSettings() {
        access.state = AiAvailability.NotSetUp
        show()
        typeQuery()

        tapParse()

        composeRule.onNodeWithText("Set up AI").assertIsDisplayed()
        composeRule.onAllNodesWithText("Cancel").onLast().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Set up AI").assertCountEquals(0)
        assertEquals(0, openedSettings)

        tapParse()
        composeRule.onNodeWithText("Open Settings").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openedSettings)
        composeRule.onAllNodesWithText("Set up AI").assertCountEquals(0)
    }

    @Test
    fun aRefinementShowsTheTurnWithUndoAndThePreviousCarbs() {
        show()
        typeQuery()
        tapParse()
        analysis.responder = { respond(listOf(eggs(3.0))) }

        val line = hasSetTextAction() and hasText("Not right?", substring = true)
        composeRule.openRefine()
        composeRule.onNode(line).performScrollTo().performTextInput("three eggs")
        composeRule.onNode(hasSetTextAction() and hasText("three eggs")).performImeAction()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("You: \"three eggs\"").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertIsDisplayed()
        composeRule.onNodeWithText("was ~1").assertIsDisplayed()
        assertEquals("three eggs", analysis.inputs.last().clarification)
    }

    @Test
    fun theConsentDialogOpensFromTheParseRowAndAgreeStartsTheParse() {
        access.state = AiAvailability.NeedsConsent("Acme AI", "api.acme.test")
        show()
        typeQuery()

        tapParse()

        composeRule.onNodeWithText("Send this meal to Acme AI?").assertIsDisplayed()
        assertEquals(0, analysis.inputs.size)

        composeRule.onNodeWithText("Agree").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("api.acme.test"), access.agreed)
        assertEquals(1, analysis.inputs.size)
        composeRule.onAllNodesWithText("Send this meal to Acme AI?").assertCountEquals(0)
        composeRule.onNodeWithText("ADDED · AI DRAFT — CHECK").assertIsDisplayed()
    }

    @Test
    fun notNowOnTheConsentDialogSendsNothing() {
        access.state = AiAvailability.NeedsConsent("Acme AI", "api.acme.test")
        show()
        typeQuery()
        tapParse()

        composeRule.onNodeWithText("Not now").performClick()
        composeRule.waitForIdle()

        assertEquals(0, analysis.inputs.size)
        assertEquals(emptyList(), access.agreed)
        composeRule.onAllNodesWithText("Send this meal to Acme AI?").assertCountEquals(0)
    }

    @Test
    fun whileARefinementRunsTheLineOffersCancelParsingAndTheAiRowsStayAsTheyWere() {
        val viewModel = show()
        typeQuery()
        tapParse()
        analysis.gate = CompletableDeferred()

        val line = hasSetTextAction() and hasText("Not right?", substring = true)
        composeRule.openRefine()
        composeRule.onNode(line).performScrollTo().performTextInput("three eggs")
        composeRule.onNode(hasSetTextAction() and hasText("three eggs")).performImeAction()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("AI is parsing \"two boiled eggs\"").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel parsing").assertIsDisplayed()
        val before = viewModel.state.value.meal.components
        composeRule.onNodeWithContentDescription("Remove Boiled egg").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(before, viewModel.state.value.meal.components)

        composeRule.onNodeWithText("Cancel parsing").performClick()
        composeRule.waitForIdle()
        assertEquals(false, viewModel.state.value.meal.ai.inFlight)
        composeRule.onAllNodesWithText("Cancel parsing").assertCountEquals(0)
    }
}
