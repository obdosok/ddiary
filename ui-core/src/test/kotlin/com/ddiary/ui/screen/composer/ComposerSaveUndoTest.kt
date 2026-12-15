package com.ddiary.ui.screen.composer

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerSaveUndoTest {
    @Test
    fun undoAfterANewGlucoseSaveSoftDeletesItOnce() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val saved = repository.saved.single()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()
        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(saved.id), repository.softDeleted)
        assertNull(repository.findActiveById(saved.id))
    }

    @Test
    fun undoAfterANewInsulinSaveSoftDeletesIt() = runComposerTest {
        val repository = FakeInsulinRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onOpened()
        advanceUntilIdle()
        viewModel.insulinForm.onDoseChanged("4")
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        val saved = repository.saved.single()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(saved.id), repository.softDeleted)
        assertNull(repository.findActiveById(saved.id))
    }

    @Test
    fun undoAfterAGlucoseEditWritesBackThePreviousValuesWithTheSameIdAndProvenance() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val previous = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 0),
            source = SourceId.NFC_PEN,
            externalId = "pen-7",
            updatedAtMs = 1,
        )
        repository.emit(listOf(previous))
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(previous.id)
        advanceUntilIdle()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(130.0, repository.updated.single().value.mgDl)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val restored = repository.updated.last()
        assertEquals(previous.id, restored.id)
        assertEquals(previous.value, restored.value)
        assertEquals(previous.status, restored.status)
        assertEquals(previous.eventTime, restored.eventTime)
        assertEquals(previous.source, restored.source)
        assertEquals(previous.externalId, restored.externalId)
    }

    @Test
    fun undoAfterAnInsulinEditWritesBackThePreviousValuesWithTheSameIdAndProvenance() = runComposerTest {
        val repository = FakeInsulinRepository()
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 0))
        val previous = existingInsulinRecord(clock, source = SourceId.NFC_PEN)
        repository.emitDoses(listOf(previous))
        val viewModel = createComposerViewModel(
            clock = clock,
            insulin = InsulinFakes(repository = repository),
        )
        viewModel.onEditOpened(previous.id)
        advanceUntilIdle()
        viewModel.insulinForm.onDoseChanged("6")
        viewModel.insulinForm.onSiteSelected(null)
        viewModel.insulinForm.onAirShotChanged(true)
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(6.0, repository.updated.single().dose.units)

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        val restored = repository.updated.last()
        assertEquals(previous.id, restored.id)
        assertEquals(previous.dose, restored.dose)
        assertEquals(previous.insulinId, restored.insulinId)
        assertEquals(previous.category, restored.category)
        assertEquals(previous.eventTime, restored.eventTime)
        assertEquals(previous.injectionSite, restored.injectionSite)
        assertEquals(previous.injectionSide, restored.injectionSide)
        assertEquals(previous.isAirShot, restored.isAirShot)
        assertEquals(previous.source, restored.source)
        assertEquals(previous.externalId, restored.externalId)
        assertTrue(repository.softDeleted.isEmpty())
        assertNotNull(repository.findActiveById(previous.id))
    }

    @Test
    fun aSecondSaveReplacesThePendingUndo() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val first = repository.saved.first()

        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val second = repository.saved.last()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(second.id), repository.softDeleted)
        assertNotNull(repository.findActiveById(first.id))
        assertNull(repository.findActiveById(second.id))
    }

    @Test
    fun aLaterSaveReplacesADeleteUndo() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val record = GlucoseReading(
            id = "g1",
            value = GlucoseValue.fromMgDl(124.0),
            status = GlucosePlausibilityStatus.OK,
            eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), utcOffsetSeconds = 0),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0,
        )
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        advanceUntilIdle()

        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val saved = repository.saved.single()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(record.id, saved.id), repository.softDeleted)
        assertTrue(repository.restored.isEmpty())
        assertNull(repository.findActiveById(record.id))
        assertNull(repository.findActiveById(saved.id))
    }

    private fun runComposerTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            advanceUntilIdle()
            Dispatchers.resetMain()
        }
    }
}
