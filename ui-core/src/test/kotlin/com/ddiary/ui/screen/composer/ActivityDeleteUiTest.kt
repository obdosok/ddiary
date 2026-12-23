package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ddiary.domain.SourceId
import com.ddiary.ui.theme.DdiaryTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ActivityDeleteUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(viewModel: ComposerViewModel, sheet: Boolean = false) {
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val snackbarHostState = remember { SnackbarHostState() }
                Box {
                    if (sheet) composerSheet(viewModel)
                    composerSnackbarHost(viewModel, snackbarHostState)
                    activityDeleteDialogHost(viewModel)
                    SnackbarHost(snackbarHostState)
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun confirmDelete() {
        composeRule.onNode(
            hasText("Delete") and hasAnyAncestor(hasAnyDescendant(hasText("Delete record?"))),
        ).performClick()
    }

    private fun waitForText(text: String) =
        composeRule.waitUntil(WAIT_MS) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun theEditorDeleteNamesTheManualSessionDeletesItAndUndoRestoresIt() {
        val session = activitySession()
        val repository = FakeComposerActivityRepository().apply { sessions[session.id] = session }
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        show(viewModel, sheet = true)
        composeRule.waitUntil(WAIT_MS) {
            composeRule.onAllNodesWithContentDescription("Delete").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithContentDescription("Delete").performClick()
        waitForText("Delete record?")

        composeRule.onNodeWithText("Cycling, 45 min", substring = true).assertExists()
        composeRule.onNodeWithText("Delete only hides it here", substring = true).assertDoesNotExist()
        confirmDelete()
        waitForText("Record deleted")
        assertTrue(repository.sessions.isEmpty())

        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitUntil(WAIT_MS) { repository.sessions.isNotEmpty() }
        assertEquals(setOf(session.id), repository.sessions.keys)
    }

    @Test
    fun theChartDeleteOfAnImportedSessionSaysItOnlyHidesAndCancelDoesNothing() {
        val imported = activitySession(id = "hc1", source = SourceId.HEALTH_CONNECT)
        val repository = FakeComposerActivityRepository().apply { sessions[imported.id] = imported }
        val viewModel = createActivityViewModel(repository)
        show(viewModel)

        viewModel.activityForm.deleting.onDeleteRequested(imported.id)
        waitForText("Delete record?")
        composeRule.onNodeWithText("Delete only hides it here", substring = true).assertExists()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithText("Delete record?").fetchSemanticsNodes().size)
        assertEquals(setOf(imported.id), repository.sessions.keys)
        assertTrue(repository.deleted.isEmpty())

        viewModel.activityForm.deleting.onDeleteRequested(imported.id)
        waitForText("Delete record?")
        confirmDelete()
        waitForText("Record deleted")
        assertEquals(setOf(imported.id), repository.deleted.keys)
    }

    private companion object {
        const val WAIT_MS = 5_000L
    }
}
