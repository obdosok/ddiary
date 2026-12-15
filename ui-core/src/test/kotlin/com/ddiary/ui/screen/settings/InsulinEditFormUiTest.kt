package com.ddiary.ui.screen.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.ddiary.domain.insulin.InsulinCategory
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
class InsulinEditFormUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyNameShowsTheRequiredInlineError() {
        val harness = InsulinEditHarness()
        composeRule.showEditForm(harness.viewModel(), insulinId = null)

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Enter a name.").assertIsDisplayed()
    }

    @Test
    fun takenNameShowsTheTakenInlineError() {
        val harness = InsulinEditHarness()
        composeRule.showEditForm(harness.viewModel(), insulinId = null)

        composeRule.onNodeWithText("Name").performTextInput("fiasp")
        composeRule.onNodeWithText("Bolus").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("This name is already in the list.").assertIsDisplayed()
    }

    @Test
    fun typeLockedShowsTheMessageUnderTheChipsAndKeepsTheStoredType() {
        val harness = InsulinEditHarness()
        harness.insulin.used += "custom-bolus"
        composeRule.showEditForm(harness.viewModel(), insulinId = "custom-bolus")

        composeRule.onNodeWithText("Basal").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("A dose already uses this insulin, so its type can't change.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Bolus").assertIsSelected()
    }

    @Test
    fun hideDialogFocusesCancelFirstAndHidesTheEntry() {
        val harness = InsulinEditHarness()
        var returned = 0
        composeRule.showEditForm(
            viewModel = harness.viewModel(),
            insulinId = "custom-bolus",
            onReturnToCatalog = { returned += 1 },
        )
        val message = "Hide \u201CHome Bolus\u201D? It leaves the lists; records keep it."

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

        assertTrue(harness.catalog.entries.value.first { it.id == "custom-bolus" }.isHidden)
        assertEquals(1, returned)
    }

    @Test
    fun backWithChangesShowsTheDiscardDialogAndDiscardsNothing() {
        val harness = InsulinEditHarness()
        var returned = 0
        composeRule.showEditForm(
            viewModel = harness.viewModel(),
            insulinId = null,
            onReturnToCatalog = { returned += 1 },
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
        assertTrue(harness.catalog.inserted.isEmpty())
    }

    @Test
    fun loadingFormShowsNoEditableFieldsOrActions() {
        val harness = InsulinEditHarness()
        harness.catalog.delayObservations()
        val viewModel = harness.viewModel()
        composeRule.showEditForm(viewModel, insulinId = "custom-bolus", waitForLoaded = false)

        composeRule.onNodeWithText("Name").assertDoesNotExist()
        composeRule.onNodeWithText("Bolus").assertDoesNotExist()
        composeRule.onNodeWithText("Onset (optional)").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertDoesNotExist()
        composeRule.onNodeWithText("Hide").assertDoesNotExist()

        harness.catalog.releaseObservations()
        composeRule.waitUntil(5_000) {
            val state = viewModel.state.value
            !state.isLoading && state.name == "Home Bolus"
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Home Bolus").assertIsDisplayed()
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

    private fun ComposeContentTestRule.showEditForm(
        viewModel: InsulinEditViewModel,
        insulinId: String?,
        waitForLoaded: Boolean = true,
        onReturnToCatalog: () -> Unit = {},
    ) {
        setContent {
            DdiaryTheme(darkTheme = false) {
                insulinEditForm(
                    viewModel = viewModel,
                    insulinId = insulinId,
                    onReturnToCatalog = onReturnToCatalog,
                    contentPadding = PaddingValues(),
                )
            }
        }
        waitForIdle()
        if (insulinId != null && waitForLoaded) {
            waitUntil(5_000) {
                val state = viewModel.state.value
                !state.isLoading && state.editingId == insulinId && state.name.isNotEmpty()
            }
        }
        waitForIdle()
    }
}
