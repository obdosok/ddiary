package com.ddiary.ui.screen.composer

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealDuration
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

@OptIn(ExperimentalCoroutinesApi::class)
class MealFormDirtyAndSessionTest {
    @Test
    fun dirtyTracksDescriptionAndComponentsAndResetsOnOpen() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        assertFalse(viewModel.state.value.meal.differsFromOpening())

        viewModel.mealForm.onDescriptionChanged("Oats")
        assertTrue(viewModel.state.value.meal.differsFromOpening())
        viewModel.mealForm.onDescriptionChanged("")
        assertFalse(viewModel.state.value.meal.differsFromOpening())

        viewModel.mealForm.onComponentAdded("Oats")
        val key = requireNotNull(viewModel.state.value.meal.expandedKey)
        assertTrue(viewModel.state.value.meal.differsFromOpening())
        viewModel.mealForm.onComponentCountChanged(key, "2")
        assertTrue(viewModel.state.value.meal.differsFromOpening())
        viewModel.mealForm.onComponentRemoved(key)
        assertFalse(viewModel.state.value.meal.differsFromOpening())

        viewModel.mealForm.onDescriptionChanged("Oats")
        viewModel.onOpened()
        assertFalse(viewModel.state.value.meal.differsFromOpening())
        assertEquals("", viewModel.state.value.meal.description)
        assertTrue(viewModel.state.value.meal.components.isEmpty())
    }

    @Test
    fun dirtyTracksPortionFactorAndDuration() = runMealFormTest {
        val opened = MealFormUiState()
        assertFalse(opened.differsFromOpening())
        assertTrue(opened.copy(portionFactor = 1.5).differsFromOpening())
        assertTrue(opened.copy(duration = MealDuration.ABOUT_30).differsFromOpening())
    }

    @Test
    fun discardConfirmationAppearsForADirtyMealAndClosesOnConfirm() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        viewModel.addSliceComponent(name = "Oats")

        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.discardDialogVisible)

        viewModel.onDiscardDismissed()
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.onDismissRequested())
        assertNull(viewModel.onDiscardConfirmed())
        assertFalse(viewModel.state.value.isOpen)
        assertTrue(mealRepository.inserted.isEmpty())
    }

    @Test
    fun mealStateIsKeptWhenSwitchingTabs() = runMealFormTest {
        val viewModel = createComposerViewModel()
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("Oats")
        val key = viewModel.addSliceComponent(name = "Oats")

        viewModel.onTabSelected(ComposerTab.GLUCOSE)
        assertEquals("Oats", viewModel.state.value.meal.description)
        assertEquals(key, viewModel.state.value.meal.components.single().key)
        viewModel.onTabSelected(ComposerTab.INSULIN)
        assertEquals("Oats", viewModel.state.value.meal.description)
        assertEquals(key, viewModel.state.value.meal.components.single().key)
        assertTrue(viewModel.state.value.meal.differsFromOpening())
    }

    @Test
    fun dismissIsBlockedWhileTheMealIsSaving() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.meal.isSaving)

        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun lateSuccessAfterReopenDoesNotCloseOrMarkTheNewForm() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("Old")
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.meal.isSaving)

        viewModel.onOpened()
        gate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals("", state.meal.description)
        assertTrue(state.meal.components.isEmpty())
        assertFalse(state.meal.isSaving)
        assertFalse(state.meal.saveErrorVisible)
        assertTrue(effects.isEmpty())
        assertEquals("Old", mealRepository.inserted.single().meal.text)
    }

    @Test
    fun lateSuccessAfterBasalOpenDoesNotCloseTheBasalSheet() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("Old")
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()

        viewModel.onOpenedForBasal(LANTUS, InsulinUnits(13.75))
        gate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(InsulinCategory.BASAL, state.insulin.category)
        assertEquals("13.75", state.insulin.doseText)
        assertEquals("", state.meal.description)
        assertTrue(state.meal.components.isEmpty())
        assertFalse(state.meal.isSaving)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun lateFailureAfterEditOpenDoesNotMarkTheEditedRecordForm() = runMealFormTest {
        val glucoseRepository = FakeGlucoseRepository()
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        mealRepository.insertFailure = IllegalStateException("disk full")
        val record = glucoseRecord()
        glucoseRepository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = glucoseRepository,
            insulin = InsulinFakes(meal = mealRepository),
        )
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("Old")
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()

        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        assertEquals(record.id, viewModel.state.value.editingRecordId)
        gate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(record.id, state.editingRecordId)
        assertNotNull(state.glucose.valueText)
        assertEquals("", state.meal.description)
        assertTrue(state.meal.components.isEmpty())
        assertFalse(state.meal.isSaving)
        assertFalse(state.meal.saveErrorVisible)
    }

    @Test
    fun deleteRequestIsIgnoredWhileTheMealIsSaving() = runMealFormTest {
        val glucoseRepository = FakeGlucoseRepository()
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        val record = glucoseRecord()
        glucoseRepository.emit(listOf(record))
        val viewModel = createComposerViewModel(
            repository = glucoseRepository,
            insulin = InsulinFakes(meal = mealRepository),
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.meal.isSaving)

        viewModel.recordActions.onDeleteRequested()

        assertNull(viewModel.state.value.deletePrompt)
        gate.complete(Unit)
        advanceUntilIdle()
    }

    private fun glucoseRecord(): GlucoseReading = GlucoseReading(
        id = "g1",
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )
}
