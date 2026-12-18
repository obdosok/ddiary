package com.ddiary.ui.screen.composer

import com.ddiary.common.Severity
import com.ddiary.diary.DeleteRecordUseCase
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinEntryService
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.FavouritesUseCase
import com.ddiary.diary.MealEntryService
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ObserveRecentMealsUseCase
import com.ddiary.diary.RepeatMealUseCase
import com.ddiary.diary.ResolveDefaultInsulinUseCase
import com.ddiary.diary.RestoreRecordUseCase
import com.ddiary.diary.SuggestMealsUseCase
import com.ddiary.diary.SuggestQuickMealsUseCase
import com.ddiary.diary.UndoSaveUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.EmptyFoodDefaultsSource
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseDisplay
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.screen.manualglucose.ManualGlucoseValidationError
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComposerViewModelTest {
    @Test
    fun startsClosedAndOpensCleanAtNow() = runComposerTest {
        val epochMs = epochMs(2026, 12, 14, 12, 30)
        val viewModel = createViewModel(clock = FakeClock(epochMs, offsetSeconds = 2 * 3_600))
        assertFalse(viewModel.state.value.isOpen)
        viewModel.onOpened()
        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(ComposerTab.MEAL, state.selectedTab)
        assertEquals(epochMs, state.time.anchor.utcEpochMs)
        assertEquals(LocalTime.of(14, 30), state.time.selected.localDateTime().toLocalTime())
        assertFalse(state.time.changed)
        assertFalse(state.time.futureClamped)
        assertEquals("", state.glucose.valueText)
        assertNull(state.glucose.validationError)
        assertEquals(DisplayUnit.MG_DL, state.glucose.displayUnit)
        assertEquals("30\u2013500\u00A0mg/dL", state.glucose.rangeText)
        assertFalse(state.discardDialogVisible)
    }

    @Test
    fun earlierChipsAccumulateFromTheSelectedTime() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(30)
        assertEquals(LocalTime.of(11, 30), selectedLocalTime(viewModel))
        viewModel.timeChip.onEarlierClicked(10)
        viewModel.timeChip.onEarlierClicked(10)
        assertEquals(LocalTime.of(11, 10), selectedLocalTime(viewModel))
        assertTrue(viewModel.state.value.time.changed)
        assertFalse(viewModel.state.value.time.futureClamped)
    }

    @Test
    fun aPickedFutureTimeIsClampedToNowWithTheMessage() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onTimeChipClicked()
        assertTrue(viewModel.state.value.time.datePickerVisible)
        viewModel.timeChip.onDateSelected(LocalDate.of(2026, 12, 14))
        assertTrue(viewModel.state.value.time.timePickerVisible)
        viewModel.timeChip.onTimeSelected(LocalTime.of(23, 0))
        val state = viewModel.state.value
        assertEquals(clock.epochMs, state.time.selected.utcEpochMs)
        assertTrue(state.time.futureClamped)
        assertTrue(state.time.changed)
        assertFalse(state.time.datePickerVisible)
        assertFalse(state.time.timePickerVisible)
    }

    @Test
    fun anEarlierPickedTimeKeepsTheEnteredOffsetAndClearsTheClampMessage() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onTimeSelected(LocalTime.of(23, 0))
        assertTrue(viewModel.state.value.time.futureClamped)
        viewModel.timeChip.onTimeSelected(LocalTime.of(9, 15))
        val state = viewModel.state.value
        assertEquals(LocalTime.of(9, 15), selectedLocalTime(viewModel))
        assertFalse(state.time.futureClamped)
        assertEquals(epochMs(2026, 12, 14, 9, 15), state.time.selected.utcEpochMs)
    }

    @Test
    fun cancellingTheTimePickerKeepsThePreviousTime() = runComposerTest {
        val viewModel = createViewModel(clock = FakeClock(epochMs(2026, 12, 14, 12, 0)))
        viewModel.onOpened()
        val anchor = viewModel.state.value.time.selected
        viewModel.timeChip.onTimeChipClicked()
        viewModel.timeChip.onDateSelected(LocalDate.of(2026, 12, 10))
        viewModel.timeChip.onTimePickerVisibilityChanged(false)
        val state = viewModel.state.value
        assertEquals(anchor, state.time.selected)
        assertNull(state.time.pendingDate)
        assertFalse(state.time.changed)
    }

    @Test
    fun theNowChipResetsToTheAnchorAndClearsTheChangedState() = runComposerTest {
        val viewModel = createViewModel(clock = FakeClock(epochMs(2026, 12, 14, 12, 0)))
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(60)
        assertTrue(viewModel.state.value.time.changed)
        viewModel.timeChip.onNowClicked()
        val state = viewModel.state.value
        assertEquals(state.time.anchor, state.time.selected)
        assertFalse(state.time.changed)
    }

    @Test
    fun basalEntryOpensPrefilledAsBasalWithTheScheduledInsulinDoseAndNow() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val viewModel = createViewModel(clock = clock)
        viewModel.onOpenedForBasal(LANTUS, InsulinUnits(13.75))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertEquals(ComposerTab.INSULIN, state.selectedTab)
        assertEquals(InsulinCategory.BASAL, state.insulin.category)
        assertEquals(LANTUS, state.insulin.insulinId)
        assertEquals("13.75", state.insulin.doseText)
        assertEquals(clock.epochMs, state.time.selected.utcEpochMs)
        assertEquals(state.time.anchor, state.time.selected)
        assertFalse(state.time.changed)
        assertFalse(state.discardDialogVisible)
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun savingThePrefilledBasalEntryUsesTheEntryServiceAndTheDuplicateCheck() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val repository = FakeInsulinRepository()
        val viewModel = createComposerViewModel(
            clock = clock,
            insulin = InsulinFakes(repository = repository),
        )
        viewModel.onOpenedForBasal(LANTUS, InsulinUnits(13.75))
        advanceUntilIdle()

        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.saved.single()
        assertEquals(InsulinCategory.BASAL, saved.category)
        assertEquals(LANTUS, saved.insulinId)
        assertEquals(13.75, saved.dose.units)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(clock.epochMs, saved.eventTime.utcEpochMs)
        assertEquals(1, repository.duplicateChecks)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun changingAPrefilledBasalFieldAsksBeforeDiscarding() = runComposerTest {
        val viewModel = createViewModel(clock = FakeClock(epochMs(2026, 12, 14, 12, 30)))
        viewModel.onOpenedForBasal(LANTUS, InsulinUnits(14.0))
        advanceUntilIdle()

        viewModel.insulinForm.onDoseChanged("15")
        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun aCleanSheetClosesWithoutTheDiscardDialog() = runComposerTest {
        val viewModel = createViewModel()
        viewModel.onOpened()
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
    }

    @Test
    fun aChangedValueOpensTheDiscardDialogAndKeepEditingReturns() = runComposerTest {
        val viewModel = createViewModel()
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
        viewModel.onDiscardDismissed()
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
        assertEquals("124", viewModel.state.value.glucose.valueText)
    }

    @Test
    fun aChangedTimeOpensTheDiscardDialog() = runComposerTest {
        val viewModel = createViewModel(clock = FakeClock(epochMs(2026, 12, 14, 12, 0)))
        viewModel.onOpened()
        viewModel.timeChip.onEarlierClicked(10)
        assertTrue(viewModel.onDismissRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)
    }

    @Test
    fun pickingTheAnchorTimeIsNotADirtyChange() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 0))
        val viewModel = createViewModel(clock = clock)
        viewModel.onOpened()
        viewModel.timeChip.onTimeSelected(LocalTime.of(12, 0))
        assertTrue(viewModel.state.value.time.changed)
        assertFalse(viewModel.onDismissRequested())
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun discardingClosesTheSheetAndWritesNothing() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(repository = repository)
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.onDismissRequested()
        viewModel.onDiscardConfirmed()
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun invalidTextStaysInlineWithoutCallingTheService() = runComposerTest {
        val cases = listOf(
            "" to ManualGlucoseValidationError.REQUIRED,
            "abc" to ManualGlucoseValidationError.NOT_A_NUMBER,
            "0" to ManualGlucoseValidationError.NOT_POSITIVE,
            "-5" to ManualGlucoseValidationError.NOT_POSITIVE,
        )
        for ((text, expected) in cases) {
            val repository = FakeGlucoseRepository()
            val idGenerator = FakeIdGenerator()
            val viewModel = createViewModel(repository = repository, idGenerator = idGenerator)
            viewModel.onOpened()
            viewModel.glucoseForm.onValueChanged(text)
            viewModel.glucoseForm.onSaveClicked()
            advanceUntilIdle()
            assertEquals(expected, viewModel.state.value.glucose.validationError, "input '$text'")
            assertTrue(repository.saved.isEmpty(), "input '$text'")
            assertTrue(idGenerator.issued.isEmpty(), "input '$text'")
            assertFalse(viewModel.state.value.glucose.isSaving, "input '$text'")
        }
    }

    @Test
    fun savesTheGlucoseWithTheSelectedTimeAndClosesWithTheSavedEffect() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(clock = FakeClock(epochMs(2026, 12, 14, 12, 0)), repository = repository)
        val effects = mutableListOf<ComposerUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.timeChip.onTimeSelected(LocalTime.of(9, 15))
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val saved = repository.saved.single()
        assertEquals(124.0, saved.value.mgDl)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(EventTime(epochMs(2026, 12, 14, 9, 15), utcOffsetSeconds = 0), saved.eventTime)
        assertEquals(listOf<ComposerUiEffect>(ComposerUiEffect.Saved), effects)
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.glucose.isSaving)
    }

    @Test
    fun anOutOfRangeReadingIsWrittenOnlyAfterConfirmationWithTheSameTrace() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository = repository, idGenerator = idGenerator)
        viewModel.onOpened()
        val text = (MIN_PLAUSIBLE_MG_DL - 1.0).toString()
        viewModel.glucoseForm.onValueChanged(text)
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val confirmation = assertNotNull(viewModel.state.value.glucose.pendingOutOfRange)
        assertEquals("30\u2013500\u00A0mg/dL", confirmation.rangeText)
        assertTrue(repository.saved.isEmpty())
        assertEquals(1, idGenerator.issued.size)
        viewModel.glucoseForm.onOutOfRangeDismissed()
        assertNull(viewModel.state.value.glucose.pendingOutOfRange)
        assertEquals(text, viewModel.state.value.glucose.valueText)
        assertTrue(repository.saved.isEmpty())
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(2, idGenerator.issued.size)
        assertNotEquals(idGenerator.issued[0], idGenerator.issued[1])
        viewModel.glucoseForm.onOutOfRangeConfirmed()
        advanceUntilIdle()
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, repository.saved.single().status)
        assertEquals(3, idGenerator.issued.size)
        assertNull(viewModel.state.value.glucose.pendingOutOfRange)
        assertFalse(viewModel.state.value.isOpen)
    }

    @Test
    fun marksTheSaveInProgressAndIgnoresADoubleTap() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val gate = CompletableDeferred<Unit>()
        repository.saveGate = gate
        val viewModel = createViewModel(repository = repository)
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.glucose.isSaving)
        assertTrue(viewModel.onDismissRequested())
        viewModel.glucoseForm.onSaveClicked()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, repository.saved.size)
        assertFalse(viewModel.state.value.glucose.isSaving)
    }

    @Test
    fun aStorageFailureKeepsTheSheetAndTheInputAndIsNotLoggedTwice() = runComposerTest {
        val repository = FakeGlucoseRepository()
        repository.saveFailure = IllegalStateException("disk full")
        val logger = FakeLogger()
        val viewModel = createViewModel(
            clock = FakeClock(epochMs(2026, 12, 14, 12, 0)),
            repository = repository,
            logger = logger,
        )
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.timeChip.onTimeSelected(LocalTime.of(7, 5))
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        val state = viewModel.state.value
        assertTrue(state.isOpen)
        assertTrue(state.glucose.saveErrorVisible)
        assertEquals("124", state.glucose.valueText)
        assertEquals(LocalTime.of(7, 5), selectedLocalTime(viewModel))
        assertFalse(state.glucose.isSaving)
        assertEquals("diary.glucose_write_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsARedactedErrorWithoutHealthData() = runComposerTest {
        val idGenerator = FakeIdGenerator(failureOnCall = 2, failureMessage = "124 mg/dL")
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository = FakeGlucoseRepository(),
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onOpened()
        viewModel.glucoseForm.onValueChanged("124")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.glucose.saveErrorVisible)
        assertEquals("124", viewModel.state.value.glucose.valueText)
        val record = logger.records.single()
        assertEquals("ui.manual_glucose_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        val error = assertNotNull(record.error)
        assertTrue(error.typeName.endsWith("IllegalStateException"))
        assertFalse(error.stackTrace.contains("124"))
    }

    @Test
    fun opensGlucoseAndInsulinRecordsIntoLockedForms() = runComposerTest {
        val glucose = openGlucose(FakeGlucoseRepository())
        val glucoseState = glucose.state.value
        assertEquals("g1", glucoseState.editingRecordId)
        assertEquals(ComposerTab.GLUCOSE, glucoseState.selectedTab)
        assertEquals("124", glucoseState.glucose.valueText)
        assertEquals(glucoseReading().eventTime, glucoseState.time.selected)
        glucose.onTabSelected(ComposerTab.INSULIN)
        assertEquals(ComposerTab.GLUCOSE, glucose.state.value.selectedTab)

        val record = insulinRecord().copy(dose = InsulinUnits(4.5), isAirShot = true)
        val insulin = openInsulin(FakeInsulinRepository(), record)
        val state = insulin.state.value
        assertEquals("4.5", state.insulin.doseText)
        assertEquals(FIASP, state.insulin.insulinId)
        assertTrue(state.insulin.isAirShot)
        insulin.insulinForm.onCategorySelected(InsulinCategory.BASAL)
        assertEquals(InsulinCategory.BOLUS, insulin.state.value.insulin.category)
    }

    @Test
    fun editorShiftsAccumulateKeepTheOffsetAndClampToNow() = runComposerTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val repository = FakeGlucoseRepository()
        val record = glucoseReading(hour = 11, minute = 0, offsetSeconds = 7_200)
        val viewModel = openGlucose(repository, record, clock)
        viewModel.timeChip.onEarlierClicked(30)
        assertEquals(epochMs(2026, 12, 14, 10, 30), viewModel.state.value.time.selected.utcEpochMs)
        assertEquals(7_200, viewModel.state.value.time.selected.utcOffsetSeconds)
        repeat(4) { viewModel.timeChip.onLaterClicked(30) }
        viewModel.timeChip.onLaterClicked(10)
        val clamped = viewModel.state.value.time
        assertEquals(clock.epochMs, clamped.selected.utcEpochMs)
        assertEquals(7_200, clamped.selected.utcOffsetSeconds)
        assertTrue(clamped.futureClamped)

        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertEquals(clock.epochMs, repository.updated.single().eventTime.utcEpochMs)
    }

    @Test
    fun savingAirShotDoseInsulinSiteAndSideNeverRunsTheDuplicateCheck() = runComposerTest {
        val repository = FakeInsulinRepository()
        val record = insulinRecord()
        repository.duplicate = record
        val viewModel = openInsulin(repository, record)

        viewModel.insulinForm.onSiteSelected(null)
        assertNull(viewModel.state.value.insulin.site)
        assertNull(viewModel.state.value.insulin.side)
        viewModel.insulinForm.onDoseChanged("5.5")
        viewModel.insulinForm.onInsulinSelected(HUMALOG)
        viewModel.insulinForm.onSiteSelected(InjectionSite.THIGH)
        viewModel.insulinForm.onSideClicked(InjectionSide.RIGHT)
        viewModel.insulinForm.onAirShotChanged(true)
        viewModel.insulinForm.onSaveClicked()
        advanceUntilIdle()

        val updated = repository.updated.single()
        assertEquals(5.5, updated.dose.units)
        assertEquals(HUMALOG, updated.insulinId)
        assertEquals(InjectionSite.THIGH, updated.injectionSite)
        assertEquals(InjectionSide.RIGHT, updated.injectionSide)
        assertTrue(updated.isAirShot)
        assertEquals(0, repository.duplicateChecks)
    }

    @Test
    fun savingUnchangedEditsClosesWithoutWriting() = runComposerTest {
        val glucose = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val glucoseViewModel = openGlucose(glucose, idGenerator = idGenerator)
        glucoseViewModel.timeChip.onEarlierClicked(10)
        glucoseViewModel.timeChip.onLaterClicked(10)
        glucoseViewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertFalse(glucoseViewModel.state.value.isOpen)
        assertTrue(glucose.updated.isEmpty())
        assertTrue(idGenerator.issued.isEmpty())
    }

    @Test
    fun deletedRecordClosesOnSaveWithoutWriting() = runComposerTest {
        val glucose = FakeGlucoseRepository()
        val glucoseViewModel = openGlucose(glucose)
        glucose.emit(emptyList())
        glucoseViewModel.glucoseForm.onValueChanged("130")
        glucoseViewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertFalse(glucoseViewModel.state.value.isOpen)
        assertTrue(glucose.updated.isEmpty())
    }

    @Test
    fun aFailedEditKeepsTheEditorValuesAndBanner() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = openGlucose(repository)
        repository.saveFailure = IllegalStateException("disk full")
        viewModel.glucoseForm.onValueChanged("130")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.glucose.saveErrorVisible)
        assertEquals("130", viewModel.state.value.glucose.valueText)
    }

    @Test
    fun aTimeOnlyShiftKeepsTheStoredFractionalMgDlValueAndStatus() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val record = glucoseReading(id = "fractional", hour = 10, minute = 30).copy(
            value = GlucoseValue.fromMgDl(29.6),
            status = GlucosePlausibilityStatus.OUT_OF_RANGE,
        )
        val viewModel = openGlucose(repository, record, clock)
        assertEquals("30", viewModel.state.value.glucose.valueText)

        viewModel.timeChip.onEarlierClicked(10)
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()

        val updated = repository.updated.single()
        assertEquals(29.6, updated.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, updated.status)
        assertEquals(epochMs(2026, 12, 14, 10, 20), updated.eventTime.utcEpochMs)
    }

    @Test
    fun aTimeOnlyShiftKeepsTheStoredValueOfAnMmolLDisplayedReading() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val record = glucoseReading(id = "mmol", hour = 10, minute = 30)
        val viewModel = openGlucose(repository, record, clock, displayUnit = DisplayUnit.MMOL_L)
        assertEquals("6.9", viewModel.state.value.glucose.valueText)

        viewModel.timeChip.onEarlierClicked(30)
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()

        val updated = repository.updated.single()
        assertEquals(124.0, updated.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OK, updated.status)
    }

    @Test
    fun aChangedGlucoseValueInMmolLIsParsedAsToday() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val viewModel = openGlucose(repository, displayUnit = DisplayUnit.MMOL_L)

        viewModel.glucoseForm.onValueChanged("7.0")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()

        val updated = repository.updated.single()
        assertEquals(GlucoseValue.fromMmolL(7.0), updated.value)
        assertEquals(GlucosePlausibilityStatus.OK, updated.status)
    }

    @Test
    fun outOfRangeGlucoseEditAsksForConfirmationWithTheSameTrace() = runComposerTest {
        val repository = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = openGlucose(repository, idGenerator = idGenerator)

        viewModel.glucoseForm.onValueChanged("29")
        viewModel.glucoseForm.onSaveClicked()
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.glucose.pendingOutOfRange)
        assertTrue(repository.updated.isEmpty())
        assertEquals(1, idGenerator.issued.size)

        viewModel.glucoseForm.onOutOfRangeConfirmed()
        advanceUntilIdle()
        val updated = repository.updated.single()
        assertEquals(29.0, updated.value.mgDl)
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, updated.status)
    }

    private suspend fun TestScope.openGlucose(
        repository: FakeGlucoseRepository,
        record: GlucoseReading = glucoseReading(),
        clock: FakeClock = FakeClock(epochMs(2026, 12, 14, 12, 30)),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
        displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    ): ComposerViewModel {
        repository.emit(listOf(record))
        val viewModel = createViewModel(
            clock = clock,
            repository = repository,
            idGenerator = idGenerator,
            displayUnit = displayUnit,
        )
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun TestScope.openInsulin(
        repository: FakeInsulinRepository,
        record: InsulinRecord = insulinRecord(),
    ): ComposerViewModel {
        repository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        return viewModel
    }

    private fun glucoseReading(
        id: String = "g1",
        hour: Int = 10,
        minute: Int = 30,
        offsetSeconds: Int = 0,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(epochMs(2026, 12, 14, hour, minute), utcOffsetSeconds = offsetSeconds),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun insulinRecord(): InsulinRecord =
        existingInsulinRecord(FakeClock(epochMs(2026, 12, 14, 14, 0)), hour = 12, minute = 0)

    private fun selectedLocalTime(viewModel: ComposerViewModel): LocalTime =
        viewModel.state.value.time.selected.localDateTime().toLocalTime()

    private fun createViewModel(
        clock: FakeClock = FakeClock(0L),
        repository: FakeGlucoseRepository = FakeGlucoseRepository(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
        logger: FakeLogger = FakeLogger(),
        displayUnit: DisplayUnit = DisplayUnit.MG_DL,
    ): ComposerViewModel {
        val insulinRepository = FakeInsulinRepository()
        val insulinCatalog = FakeInsulinCatalogRepository()
        val mealRepository = FakeMealRepository()
        val deleteRecord = DeleteRecordUseCase(repository, insulinRepository, mealRepository, clock, logger)
        return ComposerViewModel(
            dependencies = ComposerDependencies(
                glucoseEntryService = GlucoseEntryService(repository, clock, idGenerator, logger),
                insulinEntryService = InsulinEntryService(
                    repository = insulinRepository,
                    catalogRepository = insulinCatalog,
                    resolveDefaultInsulin = ResolveDefaultInsulinUseCase(insulinCatalog, insulinRepository),
                    clock = clock,
                    idGenerator = idGenerator,
                    logger = logger,
                ),
                mealEntryService = MealEntryService(mealRepository, clock, idGenerator, logger),
                favourites = FavouritesUseCase(FakeFavouriteRepository(), mealRepository, clock, idGenerator, logger),
                suggestMeals = SuggestMealsUseCase(
                    mealRepository,
                    EmptyFoodDefaultsSource,
                    Dispatchers.Unconfined,
                ) { "en" },
                repeatMeal = RepeatMealUseCase(clock),
                recentMeals = ObserveRecentMealsUseCase(mealRepository),
                quickMeals = SuggestQuickMealsUseCase(FakeFavouriteRepository(), mealRepository, clock),
                observeInsulinCatalog = ObserveInsulinCatalogUseCase(insulinCatalog),
                observeInjectionSites = ObserveInjectionSitesUseCase(FakeSiteRepository()),
                resolveDefaultInsulin = ResolveDefaultInsulinUseCase(insulinCatalog, insulinRepository),
                glucoseRepository = repository,
                insulinRepository = insulinRepository,
                mealRepository = mealRepository,
                deleteRecord = deleteRecord,
                restoreRecord = RestoreRecordUseCase(repository, insulinRepository, mealRepository, clock, logger),
                undoSave = UndoSaveUseCase(deleteRecord, repository, insulinRepository, mealRepository, clock, logger),
                idGenerator = idGenerator,
                logger = logger,
                clock = clock,
                localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
            ),
            time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
            display = ManualGlucoseDisplay(
                unit = displayUnit,
                formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
            ),
            insulinFormatter = InsulinDoseFormatter(Locale.US),
            mealFormatter = MealNumberFormatter(Locale.US),
        )
    }

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runComposerTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            // The view model's catalog and default-insulin reads run on Main; let them finish first.
            advanceUntilIdle()
            Dispatchers.resetMain()
        }
    }
}
