package com.ddiary.ui.screen.composer

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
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
class ComposerSnackbarUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theSavedSnackbarOffersUndoThatRemovesTheNewRecord() {
        val repository = FakeGlucoseRepository()
        val viewModel = createComposerViewModel(repository = repository).apply { onOpened() }
        showComposerWithSnackbar(viewModel)

        composeRule.selectGlucoseTab()
        composeRule.onNode(hasSetTextAction()).performTextInput("124")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Saved").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Saved").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
        composeRule.waitUntil(5_000) { repository.softDeleted.isNotEmpty() }

        val saved = repository.saved.single()
        assertEquals(listOf(saved.id), repository.softDeleted)
    }

    @Test
    fun theDeletedSnackbarOffersUndoThatRestoresTheRecord() {
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val repository = FakeGlucoseRepository()
        val record = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 13, 50), utcOffsetSeconds = 0),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0,
        )
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(clock = clock, repository = repository)
        viewModel.onEditOpened(record.id)
        showComposerWithSnackbar(viewModel)

        composeRule.onNodeWithContentDescription("Delete").performClick()
        composeRule.onNode(
            androidx.compose.ui.test.hasText("Delete") and
                androidx.compose.ui.test.hasAnyAncestor(
                    androidx.compose.ui.test.hasAnyDescendant(
                        androidx.compose.ui.test.hasText("Delete record?"),
                    ),
                ),
        ).performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("Record deleted").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Record deleted").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").assertIsDisplayed().performClick()
        composeRule.waitUntil(5_000) { repository.restored.isNotEmpty() }

        assertEquals(listOf(record.id), repository.restored)
        assertTrue(repository.softDeleted.contains(record.id))
    }

    private fun showComposerWithSnackbar(viewModel: ComposerViewModel) {
        val snackbarHostState = SnackbarHostState()
        composeRule.setContent {
            DdiaryTheme(darkTheme = false) {
                val state by viewModel.state.collectAsState()
                Box {
                    SnackbarHost(hostState = snackbarHostState)
                    if (state.isOpen) composerSheet(viewModel)
                }
                composerSnackbarHost(viewModel, snackbarHostState)
            }
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            val insulin = viewModel.state.value.insulin
            insulin.insulinId != null || insulin.insulinsOfCategory.isEmpty()
        }
        composeRule.waitForIdle()
    }
}
