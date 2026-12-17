package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.RecordType
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent

class MealFormSaveAndFailureTest {
    @Test
    fun savingAValidMealPassesTheSelectedTimeAndFieldsAndClosesWithSaved() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = mealRepository),
            idGenerator = idGenerator,
        )
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(30)
        val selected = viewModel.state.value.time.selected
        viewModel.mealForm.onDescriptionChanged("  Oats & berries  ")
        val key = viewModel.addSliceComponent(
            name = "Oats",
            count = "2.5",
            carbs = "12.5",
            protein = "3",
            fat = "1.5",
        )
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val saved = mealRepository.inserted.single()
        assertEquals("  Oats & berries  ", saved.meal.text)
        assertEquals(selected, saved.eventTime)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(1.0, saved.meal.portionFactor)
        assertNull(saved.meal.duration)
        val component = saved.meal.components.single()
        assertEquals("Oats", component.name)
        assertEquals(NaturalUnit.SLICE, component.naturalUnit)
        assertEquals(2.5, component.unitCount)
        assertEquals(12.5, component.macrosPerUnit.carbsGrams)
        assertEquals(3.0, component.macrosPerUnit.proteinGrams)
        assertEquals(1.5, component.macrosPerUnit.fatGrams)
        assertNull(component.gramsPerUnit)
        assertNull(component.texture)
        assertFalse(component.isDish)
        assertEquals(com.ddiary.domain.meal.MacroSource.MANUAL, component.macroSource)
        assertEquals(2, idGenerator.issued.size)
        assertEquals(idGenerator.issued[1], saved.id)
        assertFalse(viewModel.state.value.isOpen)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Saved), effects)
        assertEquals("Oats", viewModel.state.value.meal.components.single().nameText)
        assertEquals(key, viewModel.state.value.meal.components.single().key)
    }

    @Test
    fun aDoubleSubmitWhileSavingWritesOneMealAndAllMealActionsAreIgnored() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val gate = CompletableDeferred<Unit>()
        mealRepository.insertGate = gate
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = mealRepository),
            idGenerator = idGenerator,
        )
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("Oats")
        val key = viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.meal.isSaving)

        viewModel.mealForm.onSaveClicked()
        viewModel.mealForm.onDescriptionChanged("Changed")
        viewModel.mealForm.onComponentAdded("Extra")
        viewModel.mealForm.onComponentRemoved(key)
        viewModel.mealForm.onComponentExpanded(key)
        viewModel.mealForm.onUnitDialogOpened(key)
        val during = viewModel.state.value.meal
        assertTrue(during.isSaving)
        assertEquals("Oats", during.description)
        assertEquals(listOf(key), during.components.map { it.key })
        assertEquals(key, during.expandedKey)
        assertNull(during.unitDialogFor)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, mealRepository.inserted.size)
        assertEquals(2, idGenerator.issued.size)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun saveIsIgnoredWhileDeleting() = runMealFormTest {
        val glucoseRepository = FakeGlucoseRepository()
        val mealRepository = FakeMealRepository()
        val record = glucoseRecord()
        glucoseRepository.emit(listOf(record))
        val deleteGate = CompletableDeferred<Unit>()
        glucoseRepository.softDeleteGate = deleteGate
        val viewModel = createComposerViewModel(
            repository = glucoseRepository,
            insulin = InsulinFakes(meal = mealRepository),
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        viewModel.addSliceComponent(name = "Oats")
        viewModel.recordActions.onDeleteRequested()
        viewModel.recordActions.onDeleteConfirmed()
        runCurrent()
        assertTrue(viewModel.state.value.isDeleting)

        viewModel.mealForm.onSaveClicked()
        runCurrent()

        assertFalse(viewModel.state.value.meal.isSaving)
        assertTrue(mealRepository.inserted.isEmpty())
        deleteGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(mealRepository.inserted.isEmpty())
    }

    @Test
    fun aStorageFailureKeepsTheFormAndIsLoggedOnceByTheServiceNotTheForm() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        mealRepository.insertFailure = IllegalStateException("SECRET-MEAL-TEXT 41 g could not be stored")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = mealRepository),
            logger = logger,
            idGenerator = idGenerator,
        )
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("SECRET-MEAL-TEXT")
        val key = viewModel.addSliceComponent(name = "Oats", carbs = "41")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.meal.saveErrorVisible)
        assertFalse(state.meal.isSaving)
        assertEquals("SECRET-MEAL-TEXT", state.meal.description)
        assertEquals(key, state.meal.components.single().key)
        val record = logger.records.single()
        assertEquals("diary.meal_write_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        assertFalse(record.toString().contains("SECRET-MEAL-TEXT"))
        assertFalse(record.toString().contains("41 g"))
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsUiMealSaveFailedRedacted() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator(failureOnCall = 2, failureMessage = "SECRET-MEAL-TEXT 41 g")
        val viewModel = createComposerViewModel(
            insulin = InsulinFakes(meal = mealRepository),
            logger = logger,
            idGenerator = idGenerator,
        )
        viewModel.onOpened()
        viewModel.mealForm.onDescriptionChanged("SECRET-MEAL-TEXT")
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.meal.saveErrorVisible)
        assertFalse(state.meal.isSaving)
        assertTrue(mealRepository.inserted.isEmpty())
        val record = logger.records.single()
        assertEquals("ui.meal_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
        val error = assertNotNull(record.error)
        assertFalse(error.stackTrace.contains("SECRET-MEAL-TEXT"))
        assertFalse(error.stackTrace.contains("41 g"))
    }

    @Test
    fun aServiceValidationFailureShowsTheSaveErrorWithoutLogging() = runMealFormTest {
        val draft = mealDraft()
        val harness = createMealHarness(
            scope = this,
            meal = MealFormUiState(components = listOf(draft)),
        )
        harness.store.update {
            it.copy(time = it.time.copy(selected = EventTime(harness.clock.epochMs + 60_000, 0)))
        }

        harness.controller.onSaveClicked()
        advanceUntilIdle()

        assertTrue(harness.meal.saveErrorVisible)
        assertFalse(harness.meal.isSaving)
        assertTrue(harness.logger.records.isEmpty())
        assertTrue(harness.mealRepository.inserted.isEmpty())
        assertEquals(draft, harness.meal.components.single())
    }

    @Test
    fun cancellationAndFatalErrorAreRethrownAndDoNotShowTheSaveError() = runMealFormTest {
        val caught = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            SupervisorJob() + StandardTestDispatcher(testScheduler) +
                CoroutineExceptionHandler { _, throwable -> caught += throwable },
        )
        val cancellationRepository = FakeMealRepository()
        cancellationRepository.insertFailure = kotlinx.coroutines.CancellationException("cancelled")
        val cancellation = createMealHarness(
            scope = scope,
            meal = MealFormUiState(components = listOf(mealDraft())),
            mealRepository = cancellationRepository,
        )
        cancellation.controller.onSaveClicked()
        advanceUntilIdle()
        assertTrue(cancellation.logger.records.isEmpty())
        assertFalse(cancellation.meal.saveErrorVisible)
        assertFalse(cancellation.meal.isSaving)
        assertTrue(cancellation.mealRepository.inserted.isEmpty())

        val fatalRepository = FakeMealRepository()
        val fatal = AssertionError("fatal")
        fatalRepository.insertFailure = fatal
        val fatalHarness = createMealHarness(
            scope = scope,
            meal = MealFormUiState(components = listOf(mealDraft())),
            mealRepository = fatalRepository,
        )
        fatalHarness.controller.onSaveClicked()
        advanceUntilIdle()
        assertSame(fatal, caught.single())
        assertTrue(fatalHarness.logger.records.isEmpty())
        assertFalse(fatalHarness.meal.saveErrorVisible)
        assertFalse(fatalHarness.meal.isSaving)
        scope.cancel()
    }

    @Test
    fun saveUndoOfANewMealDeletesItThroughTheViewModel() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val viewModel = createComposerViewModel(insulin = InsulinFakes(meal = mealRepository))
        viewModel.onOpened()
        viewModel.addSliceComponent(name = "Oats")
        viewModel.mealForm.onSaveClicked()
        advanceUntilIdle()
        val saved = mealRepository.inserted.single()

        viewModel.recordActions.onUndo()
        advanceUntilIdle()

        assertEquals(listOf(saved.id), mealRepository.softDeleted)
        assertNull(mealRepository.findActiveById(saved.id))
    }

    @Test
    fun aConvertedExactValueIsSavedWithoutWritingTheRoundedTextBack() = runMealFormTest {
        val draft = mealDraft().copy(
            key = 1,
            unit = NaturalUnit.SLICE,
            countText = "1",
            countExact = 1.0,
            carbsText = "1",
            carbsExact = 1.0,
            proteinText = "0",
            proteinExact = 0.0,
            fatText = "0",
            fatExact = 0.0,
            gramsPerUnit = 3.0,
        )
        val harness = createMealHarness(scope = this, meal = MealFormUiState(components = listOf(draft)))

        harness.controller.onUnitSelected(1, "g")
        harness.controller.onSaveClicked()
        advanceUntilIdle()

        val component = harness.mealRepository.inserted.single().meal.components.single()
        assertEquals(NaturalUnit.G, component.naturalUnit)
        assertEquals(3.0, component.unitCount)
        assertEquals(1.0 / 3.0, component.macrosPerUnit.carbsGrams, 1e-12)
        assertEquals(1.0, component.gramsPerUnit)
        assertEquals(1.0, harness.mealRepository.inserted.single().meal.totalMacros.carbsGrams, 1e-12)
    }

    @Test
    fun oneSaveTapUsesOneTraceIdAndValidationFailureUsesNone() = runMealFormTest {
        val mealRepository = FakeMealRepository()
        val idGenerator = FakeIdGenerator()
        val draft = mealDraft().copy(key = 1, nameText = " ")
        val harness = createMealHarness(
            scope = this,
            meal = MealFormUiState(components = listOf(draft)),
            mealRepository = mealRepository,
            idGenerator = idGenerator,
        )
        harness.controller.onSaveClicked()
        advanceUntilIdle()
        assertTrue(idGenerator.issued.isEmpty())

        harness.controller.onComponentNameChanged(1, "Oats")
        harness.controller.onSaveClicked()
        advanceUntilIdle()
        assertEquals(2, idGenerator.issued.size)
        assertEquals(idGenerator.issued[1], mealRepository.inserted.single().id)
        assertTrue(harness.logger.records.isEmpty())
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
