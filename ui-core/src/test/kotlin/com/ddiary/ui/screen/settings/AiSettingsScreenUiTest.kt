package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.ddiary.common.ApiKey
import com.ddiary.common.SecretName
import com.ddiary.common.TraceId
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AiSettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theKeyNeverAppearsInTheFieldAfterSaveOnlyKeySavedWithReplaceAndRemove() {
        val harness = AiHarness()
        show(harness)
        composeRule.onNodeWithText("Save").assertIsNotEnabled()

        composeRule.onNodeWithText("OpenAI").performClick()
        composeRule.onNodeWithText("Model").performTextInput("gpt-x")
        composeRule.onNodeWithText("Your API key").performTextInput("sk-secret-123")
        composeRule.onNodeWithText("Save").assertIsEnabled().performClick()
        composeRule.waitUntil(5_000L) { harness.secrets.storedKey != null }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Key saved").assertIsDisplayed()
        composeRule.onNodeWithText("Replace").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onAllNodesWithText("sk-secret-123", substring = true).assertCountEquals(0)
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        assertEquals("sk-secret-123", harness.secrets.storedKey)
    }

    @Test
    fun theCustomProviderShowsTheUrlFieldAndRefusesPlainHttp() {
        show(AiHarness())
        composeRule.onNodeWithText("Base URL").assertDoesNotExist()

        composeRule.onNodeWithText("Custom").performClick()
        composeRule.onNodeWithText("Base URL").performTextInput("http://example.com")
        composeRule.onNodeWithText("Use an https:// address.").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun theConsentRowReadsNotGivenUntilConsentIsStoredAndOffersNoWithdraw() {
        show(AiHarness())
        composeRule.onNodeWithText("Not given: asked before the first AI estimate").assertIsDisplayed()
        composeRule.onNodeWithText("Withdraw consent").assertDoesNotExist()
    }

    @Test
    fun theConsentRowNamesTheStoredConsentHostNotTheEditedProvider() {
        val harness = AiHarness()
        kotlinx.coroutines.runBlocking {
            harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "m")
            harness.settings.setAiConsent("api.openai.com", 1L)
        }
        show(harness)
        composeRule.onNodeWithText("Anthropic").performClick()
        composeRule.onNodeWithText("Sending meals to api.openai.com").assertIsDisplayed()
        composeRule.onNodeWithText("Sending meals to Anthropic").assertDoesNotExist()
    }

    @Test
    fun removingTheKeyAsksFirstAndWithdrawShowsOnlyWhileConsentIsGivenElseNotGiven() {
        val harness = AiHarness()
        kotlinx.coroutines.runBlocking {
            harness.settings.setAiProvider("openai", "https://api.openai.com/v1", "m")
            harness.settings.setAiConsent("api.openai.com", 1L)
            harness.secrets.put(TraceId("t"), SecretName.LLM_API_KEY, ApiKey("k"))
        }
        show(harness)

        composeRule.onNodeWithText("Sending meals to api.openai.com").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.onNodeWithText("Remove the saved key? AI estimates stop until you add a key.").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals("k", harness.secrets.storedKey)

        composeRule.onNodeWithText("Withdraw consent").performClick()
        composeRule.waitUntil(5_000L) { harness.settings.snapshotConsentHost() == null }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sending meals to api.openai.com").assertDoesNotExist()
        composeRule.onNodeWithText("Not given: asked before the first AI estimate").assertIsDisplayed()
        composeRule.onNodeWithText("Withdraw consent").assertDoesNotExist()
        assertNull(harness.settings.snapshotConsentHost())
    }

    @Test
    fun theConsentDialogNamesTheProviderAndTheHostAndOffersAgreeAndNotNow() {
        var agreed = false
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                aiConsentDialog(
                    providerName = "OpenAI",
                    host = "api.openai.com",
                    onAgree = { agreed = true },
                    onNotNow = {},
                )
            }
        }
        composeRule.onNodeWithText("Send this meal to OpenAI?").assertIsDisplayed()
        composeRule.onNodeWithText(
            "The meal's photo and text go to OpenAI (api.openai.com) with your own key. " +
                "Glucose, insulin, and personal data are never sent. Estimates can be wrong: check them before saving.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Not now").assertIsDisplayed()
        composeRule.onNodeWithText("Agree").performClick()
        assertEquals(true, agreed)
    }

    @Test
    fun theSettingsListRowShowsNotSetUpOrTheProviderWithKeySaved() {
        var route: SettingsRoute? = null
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                aiSettingsRow(AiRowSummary(), onClick = { route = SettingsRoute.AI })
            }
        }
        composeRule.onNodeWithText("Not set up").assertIsDisplayed().performClick()
        assertEquals(SettingsRoute.AI, route)
        composeRule.onNode(hasClickAction() and hasContentDescription("AI")).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Not set up"))
    }

    private fun show(harness: AiHarness): AiSettingsViewModel {
        val viewModel = harness.viewModel()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                aiSettingsScreen(viewModel = viewModel, contentPadding = PaddingValues())
            }
        }
        composeRule.waitUntil(5_000L) { viewModel.state.value.isLoaded }
        composeRule.waitForIdle()
        return viewModel
    }
}
