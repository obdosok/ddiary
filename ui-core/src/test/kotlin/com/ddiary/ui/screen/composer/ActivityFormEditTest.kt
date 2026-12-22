package com.ddiary.ui.screen.composer

import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.advanceUntilIdle

class ActivityFormEditTest {
    private fun repositoryWith(vararg sessions: com.ddiary.domain.activity.ActivitySession) =
        FakeComposerActivityRepository().apply { sessions.forEach { this.sessions[it.id] = it } }

    @Test
    fun aManualSessionOpensInTheEditorWithItsValues() = runActivityTest {
        val session = activitySession()
        val viewModel = createActivityViewModel(repositoryWith(session))

        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(session.id, state.editingRecordId)
        assertEquals(ComposerTab.ACTIVITY, state.selectedTab)
        assertEquals(ActivityType.CYCLING, state.activity.values.type)
        assertEquals("45", state.activity.values.durationText)
        assertEquals(ActivityIntensity.MODERATE, state.activity.values.intensity)
        assertEquals("park", state.activity.values.note)
        assertEquals(session.start, state.time.selected)
    }

    @Test
    fun showOnChartOfAManualSessionTargetsItsStartAndClosesTheEditor() = runActivityTest {
        val session = activitySession()
        val viewModel = createActivityViewModel(repositoryWith(session))
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        assertEquals(session.start, viewModel.onShowOnChart())
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun anImportedSessionIsNotOpenedForEditing() = runActivityTest {
        val imported = activitySession(id = "hc1", source = SourceId.HEALTH_CONNECT)
        val viewModel = createActivityViewModel(repositoryWith(imported))

        viewModel.activityForm.editing.onEditOpened(imported.id)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isOpen)
        assertNull(viewModel.state.value.editingRecordId)
    }

    @Test
    fun aMissingSessionIsNotOpened() = runActivityTest {
        val viewModel = createActivityViewModel()
        viewModel.activityForm.editing.onEditOpened("nope")
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun theStartDoesNotFollowTheDurationWhileEditing() = runActivityTest {
        val session = activitySession()
        val viewModel = createActivityViewModel(repositoryWith(session))
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        viewModel.activityForm.onDurationChipSelected(90)

        assertEquals(session.start, viewModel.state.value.time.selected)
    }

    @Test
    fun saveUpdatesTheSameSessionKeepingItsProvenance() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()
        viewModel.activityForm.onDurationChipSelected(60)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.MODERATE)

        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.sessions.getValue(session.id)
        assertEquals(1, repository.sessions.size)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(session.start, saved.start)
        assertEquals(session.start.utcEpochMs + 60 * MINUTE_MS, saved.endUtcMs)
        assertNull(saved.intensity)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun saveWithoutChangesClosesWithoutAWrite() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()

        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()

        assertEquals(0, repository.updateCount)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun undoAfterAnEditWritesTheOldValuesBack() = runActivityTest {
        val session = activitySession()
        val repository = repositoryWith(session)
        val viewModel = createActivityViewModel(repository)
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()
        viewModel.activityForm.onTypeSelected(ActivityType.RUNNING)
        viewModel.activityForm.onNoteChanged("changed")
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        assertEquals(ActivityType.RUNNING, repository.sessions.getValue(session.id).type)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(session, repository.sessions.getValue(session.id))
    }

    @Test
    fun anEditedFormAsksBeforeDiscarding() = runActivityTest {
        val session = activitySession()
        val viewModel = createActivityViewModel(repositoryWith(session))
        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.isOpen)

        viewModel.activityForm.editing.onEditOpened(session.id)
        advanceUntilIdle()
        viewModel.activityForm.onNoteChanged("x")
        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
    }
}
