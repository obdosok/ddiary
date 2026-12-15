package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowViewRootImpl
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SiteEditFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyNameShowsTheRequiredInlineError() {
        val harness = SiteEditHarness()
        composeRule.showSiteEditForm(harness.viewModel(), siteId = null)

        composeRule.onNodeWithText("Save")
            .assertHeightIsAtLeast(56.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Enter a name.").assertIsDisplayed()
    }

    @Test
    fun takenNameShowsTheTakenInlineError() {
        val harness = SiteEditHarness()
        composeRule.showSiteEditForm(harness.viewModel(), siteId = null)

        composeRule.onNodeWithText("Name").performTextInput("lipodystrophy zone")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("This name is already in the list.").assertIsDisplayed()
    }

    @Test
    fun hideDialogFocusesCancelFirstAndHidesTheSite() {
        val harness = SiteEditHarness()
        var returned = 0
        composeRule.showSiteEditForm(
            viewModel = harness.viewModel(),
            siteId = "site-1",
            onReturnToSites = { returned += 1 },
        )
        val message = "Hide \u201CLipodystrophy zone\u201D? The site leaves the lists; records keep it."

        composeRule.onNodeWithText("Hide").performClick()
        composeRule.waitForIdle()
        composeRule.focusLatestDialogWindow()
        composeRule.onNodeWithText(message).assertIsDisplayed()
        composeRule.onNode(dialogAction("Cancel", message)).assertIsFocused()
        composeRule.onNode(dialogAction("Cancel", message)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(message).assertDoesNotExist()

        composeRule.onNodeWithText("Hide").performClick()
        composeRule.onNode(dialogAction("Hide", message)).performClick()
        composeRule.waitForIdle()

        assertTrue(harness.sites.sites.value.single().isHidden)
        assertEquals(1, returned)
    }

    @Test
    fun backWithChangesShowsTheDiscardDialogAndDiscardsNothing() {
        val harness = SiteEditHarness()
        var returned = 0
        composeRule.showSiteEditForm(
            viewModel = harness.viewModel(),
            siteId = null,
            onReturnToSites = { returned += 1 },
        )

        composeRule.onNodeWithText("Name").performTextInput("Draft")
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        composeRule.focusLatestDialogWindow()
        composeRule.onNodeWithText("Discard changes?").assertIsDisplayed()
        composeRule.onNodeWithText("What you entered won't be saved.").assertIsDisplayed()
        composeRule.onNodeWithText("Keep editing").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard changes?").assertDoesNotExist()

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Discard").performClick()
        composeRule.waitForIdle()

        assertEquals(1, returned)
        assertTrue(harness.sites.inserted.isEmpty())
    }

    @Test
    fun loadingFormShowsNoEditableFieldsOrActions() {
        val harness = SiteEditHarness()
        harness.sites.delayObservations()
        val viewModel = harness.viewModel()
        composeRule.showSiteEditForm(viewModel, siteId = "site-1", waitForLoaded = false)

        composeRule.onNodeWithText("Name").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertDoesNotExist()
        composeRule.onNodeWithText("Hide").assertDoesNotExist()

        harness.sites.releaseObservations()
        composeRule.waitUntil(5_000) {
            val state = viewModel.state.value
            !state.isLoading && state.name == "Lipodystrophy zone"
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Lipodystrophy zone").assertIsDisplayed()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test
    fun addFormShowsNoHideAction() {
        val harness = SiteEditHarness()
        composeRule.showSiteEditForm(harness.viewModel(), siteId = null)

        composeRule.onNodeWithText("Hide").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertIsDisplayed()
    }

    private fun ComposeContentTestRule.focusLatestDialogWindow() {
        val dialog = requireNotNull(ShadowDialog.getLatestDialog()) { "no dialog is shown" }
        val decor = requireNotNull(dialog.window?.decorView) { "dialog has no decor view" }
        val viewRoot = requireNotNull(ReflectionHelpers.callInstanceMethod<Any>(decor, "getViewRootImpl"))
        runOnUiThread {
            Shadow.extract<ShadowViewRootImpl>(viewRoot).callWindowFocusChanged(true)
        }
        waitForIdle()
    }

    private fun dialogAction(action: String, message: String) =
        hasText(action) and hasAnyAncestor(hasAnyDescendant(hasText(message)))

    private fun ComposeContentTestRule.showSiteEditForm(
        viewModel: SiteEditViewModel,
        siteId: String?,
        waitForLoaded: Boolean = true,
        onReturnToSites: () -> Unit = {},
    ) {
        setContent {
            DdiaryTheme(darkTheme = false) {
                siteEditForm(
                    viewModel = viewModel,
                    siteId = siteId,
                    onReturnToSites = onReturnToSites,
                    contentPadding = PaddingValues(),
                )
            }
        }
        waitForIdle()
        if (siteId != null && waitForLoaded) {
            waitUntil(5_000) {
                val state = viewModel.state.value
                !state.isLoading && state.editingId == siteId && state.name.isNotEmpty()
            }
        }
        waitForIdle()
    }
}
