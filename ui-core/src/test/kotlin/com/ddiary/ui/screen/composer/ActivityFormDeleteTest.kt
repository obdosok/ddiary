package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle

class ActivityFormDeleteTest {
    private fun repositoryWith(vararg sessions: com.ddiary.domain.activity.ActivitySession) =
        FakeComposerActivityRepository().apply { sessions.forEach { this.sessions[it.id] = it } }

    @Test
    fun theEditorDeleteAsksFirstAndCancelDeletesNothing() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        viewModel.activityForm.deleting.onDeleteRequested(session.id)
        advanceUntilIdle()
        val prompt = viewModel.activityForm.deleting.request.value?.prompt
        viewModel.activityForm.deleting.onDismissed()
        advanceUntilIdle()

        val time = prompt?.timeText.orEmpty()
        val expected = DeleteRecordPrompt.Activity(ActivityType.CYCLING, 45, time, SourceId.MANUAL)
        assertEquals(expected, prompt)
        assertNull(viewModel.activityForm.deleting.request.value)
        assertTrue(viewModel.state.value.isOpen)
        assertEquals(setOf(session.id), repository.sessions.keys)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun confirmingDeletesClosesTheEditorAndUndoRestoresTheSession() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        viewModel.activityForm.deleting.onDeleteRequested(session.id)
        advanceUntilIdle()
        viewModel.activityForm.deleting.onConfirmed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertEquals(ComposerUiEffect.Deleted, viewModel.effects.first())
        assertTrue(repository.sessions.isEmpty())
        assertEquals(setOf(session.id), repository.deleted.keys)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(setOf(session.id), repository.sessions.keys)
        assertTrue(repository.deleted.isEmpty())
    }

    @Test
    fun anImportedSessionFromTheChartIsHiddenWithoutOpeningTheEditorAndUndoRestoresIt() = runActivityTest {
        val imported = activitySession(id = "hc1", source = SourceId.HEALTH_CONNECT)
        val repository = repositoryWith(imported)
        val viewModel = createActivityViewModel(repository)

        viewModel.activityForm.deleting.onDeleteRequested(imported.id)
        advanceUntilIdle()
        assertEquals(SourceId.HEALTH_CONNECT, viewModel.activityForm.deleting.request.value?.prompt?.source)
        viewModel.activityForm.deleting.onConfirmed()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertEquals(ComposerUiEffect.Deleted, viewModel.effects.first())
        assertEquals(setOf(imported.id), repository.deleted.keys)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(setOf(imported.id), repository.sessions.keys)
    }

    @Test
    fun aMissingSessionShowsNoConfirmation() = runActivityTest {
        val viewModel = createActivityViewModel()

        viewModel.activityForm.deleting.onDeleteRequested("nope")
        advanceUntilIdle()

        assertNull(viewModel.activityForm.deleting.request.value)
    }

    @Test
    fun aStorageFailureKeepsTheEditorOpenWithTheDeleteError() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()
        viewModel.activityForm.deleting.onDeleteRequested(session.id)
        advanceUntilIdle()

        repository.writeFailure = IllegalStateException("disk full")
        viewModel.activityForm.deleting.onConfirmed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.deleteErrorVisible)
        assertFalse(state.isDeleting)
        assertEquals(setOf(session.id), repository.sessions.keys)
    }
}
