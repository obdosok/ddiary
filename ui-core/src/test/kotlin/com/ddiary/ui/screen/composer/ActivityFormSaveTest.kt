package com.ddiary.ui.screen.composer

import com.ddiary.common.LogEventCode
import com.ddiary.domain.SourceId
import com.ddiary.domain.activity.ActivityIntensity
import com.ddiary.domain.activity.ActivityType
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityFormSaveTest {
    @Test
    fun saveWritesOneManualSessionAndClosesWithTheSavedEffect() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository)
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        viewModel.openActivityTab()
        viewModel.activityForm.onTypeSelected(ActivityType.RUNNING)
        viewModel.activityForm.onDurationChipSelected(45)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.VIGOROUS)
        viewModel.activityForm.onNoteChanged("  hill repeats ")

        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.sessions.values.single()
        assertEquals(ActivityType.RUNNING, saved.type)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(ActivityIntensity.VIGOROUS, saved.intensity)
        assertEquals("hill repeats", saved.note)
        assertEquals(ACTIVITY_NOW_MS - 45 * MINUTE_MS, saved.start.utcEpochMs)
        assertEquals(ACTIVITY_NOW_MS, saved.endUtcMs)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Saved), effects)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun anIntensityClearedByATapIsNotSaved() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository).openActivityTab()
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.LIGHT)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.LIGHT)

        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()

        assertNull(repository.sessions.values.single().intensity)
    }

    @Test
    fun anOutOfRangeDurationIsNeverSaved() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository).openActivityTab()
        listOf("0", "721", "").forEach { text ->
            viewModel.activityForm.onDurationTextChanged(text)
            viewModel.activityForm.saving.onSaveClicked()
            advanceUntilIdle()
        }
        assertEquals(0, repository.saveCount)
        assertTrue(viewModel.state.value.isOpen)
        assertFalse(viewModel.activityState.isSaving)
    }

    @Test
    fun aSessionEndingInTheFutureIsNeverSaved() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository).openActivityTab()
        viewModel.timeChip.onLaterClicked(10)
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        assertEquals(0, repository.saveCount)
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun aSessionEndingExactlyNowIsSaved() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository).openActivityTab()
        viewModel.timeChip.onLaterClicked(10)
        viewModel.activityForm.onDurationTextChanged("20")
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        assertEquals(ACTIVITY_NOW_MS, repository.sessions.values.single().endUtcMs)
    }

    @Test
    fun aStorageFailureKeepsEveryValueAndShowsTheBannerWithoutLoggingTheEntry() = runActivityTest {
        val repository = FakeComposerActivityRepository().apply { writeFailure = IllegalStateException("disk") }
        val logger = FakeLogger()
        val viewModel = createActivityViewModel(repository, logger)
            .openActivityTab()
        viewModel.activityForm.onTypeSelected(ActivityType.SWIMMING)
        viewModel.activityForm.onDurationChipSelected(60)
        viewModel.activityForm.onIntensitySelected(ActivityIntensity.LIGHT)
        viewModel.activityForm.onNoteChanged("pool secret-note")
        val before = viewModel.activityState.values

        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.activityState
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(state.saveErrorVisible)
        assertFalse(state.isSaving)
        assertEquals(before, state.values)
        assertEquals(listOf(LogEventCode("diary.activity_write_failed")), logger.records.map { it.eventCode })
        assertFalse(logger.records.joinToString { it.toString() }.contains("secret-note"))
    }

    @Test
    fun savingAgainAfterAFailureWritesTheSession() = runActivityTest {
        val repository = FakeComposerActivityRepository().apply { writeFailure = IllegalStateException("disk") }
        val viewModel = createActivityViewModel(repository).openActivityTab()
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        repository.writeFailure = null
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, repository.sessions.size)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun undoAfterANewSaveRemovesTheSession() = runActivityTest {
        val repository = FakeComposerActivityRepository()
        val viewModel = createActivityViewModel(repository).openActivityTab()
        viewModel.activityForm.saving.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, repository.sessions.size)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertTrue(repository.sessions.isEmpty())
    }
}
