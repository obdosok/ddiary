package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.glucose.MIN_PLAUSIBLE_MG_DL
import com.ddiary.ui.format.GlucoseFormatter
import com.ddiary.ui.format.UnitLabels
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import com.ddiary.ui.time.LocalDateTimeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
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
class ManualGlucoseViewModelTest {
    @Test
    fun startsEmptyWithNowSelectedAndTheListLoading() = runViewModelTest {
        val epochMs = LocalDateTime.of(2026, 12, 13, 12, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val viewModel = createViewModel(clock = FakeClock(epochMs, offsetSeconds = 2 * 3_600))
        val state = viewModel.state.value
        assertEquals("", state.valueText)
        assertEquals(LocalDate.of(2026, 12, 13), state.selectedDate)
        assertEquals(LocalTime.of(14, 30), state.selectedTime)
        assertNull(state.validationError)
        assertEquals(ManualGlucoseListState.Loading, state.readings)
        assertFalse(state.isSaving)
        assertFalse(state.saveErrorVisible)
        assertNull(state.pendingOutOfRange)
        assertFalse(state.datePickerVisible)
        assertFalse(state.timePickerVisible)
        assertEquals(DisplayUnit.MG_DL, state.displayUnit)
    }

    @Test
    fun updatesTheValueAndTheSelectedDateAndTime() = runViewModelTest {
        val viewModel = createViewModel(clock = FakeClock(0L))
        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 1, 2))
        viewModel.onTimeSelected(LocalTime.of(7, 5))
        val state = viewModel.state.value
        assertEquals("124", state.valueText)
        assertEquals(LocalDate.of(2026, 1, 2), state.selectedDate)
        assertEquals(LocalTime.of(7, 5), state.selectedTime)
        assertNull(state.validationError)
    }

    @Test
    fun pickerVisibilityIsScreenStateAndASelectionClosesItsPicker() = runViewModelTest {
        val viewModel = createViewModel()
        viewModel.onDatePickerVisibilityChanged(true)
        assertTrue(viewModel.state.value.datePickerVisible)
        assertFalse(viewModel.state.value.timePickerVisible)
        viewModel.onDatePickerVisibilityChanged(false)
        assertFalse(viewModel.state.value.datePickerVisible)
        viewModel.onDatePickerVisibilityChanged(true)
        viewModel.onDateSelected(LocalDate.of(2026, 1, 2))
        assertEquals(LocalDate.of(2026, 1, 2), viewModel.state.value.selectedDate)
        assertFalse(viewModel.state.value.datePickerVisible)
        viewModel.onTimePickerVisibilityChanged(true)
        assertTrue(viewModel.state.value.timePickerVisible)
        viewModel.onTimeSelected(LocalTime.of(7, 5))
        assertEquals(LocalTime.of(7, 5), viewModel.state.value.selectedTime)
        assertFalse(viewModel.state.value.timePickerVisible)
    }

    @Test
    fun rejectsEmptyTextAndNonPositiveValuesInlineWithoutTouchingTheService() = runViewModelTest {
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
            val issuedBefore = idGenerator.issued.size
            viewModel.onValueChanged(text)
            viewModel.onSaveClicked()
            advanceUntilIdle()
            assertEquals(expected, viewModel.state.value.validationError, "input '$text'")
            assertTrue(repository.saved.isEmpty(), "input '$text'")
            assertEquals(issuedBefore, idGenerator.issued.size, "input '$text'")
            assertFalse(viewModel.state.value.isSaving, "input '$text'")
        }
    }

    @Test
    fun savesAValidValueWithTheManualSourceAndResetsTheInputAfterSuccess() = runViewModelTest {
        val clock = FakeClock(
            LocalDateTime.of(2026, 12, 13, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            offsetSeconds = 2 * 3_600,
        )
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(clock = clock, repository = repository)
        val effects = mutableListOf<ManualGlucoseUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 12, 1))
        viewModel.onTimeSelected(LocalTime.of(8, 30))
        viewModel.onSaveClicked()
        advanceUntilIdle()
        val saved = repository.saved.single()
        val expectedEventTime = EventTime(
            LocalDateTime.of(2026, 12, 1, 8, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
            utcOffsetSeconds = 0,
        )
        assertEquals(124.0, saved.value.mgDl)
        assertEquals(SourceId.MANUAL, saved.source)
        assertEquals(expectedEventTime, saved.eventTime)
        assertEquals(listOf<ManualGlucoseUiEffect>(ManualGlucoseUiEffect.Saved), effects)
        assertEquals("", viewModel.state.value.valueText)
        assertEquals(LocalDate.of(2026, 12, 13), viewModel.state.value.selectedDate)
        assertEquals(LocalTime.of(14, 0), viewModel.state.value.selectedTime)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun confirmationShowsTheNeutralRangeDismissWritesNothingAndConfirmReusesTheTrace() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository = repository, idGenerator = idGenerator)
        val issuedBefore = idGenerator.issued.size
        val text = (MIN_PLAUSIBLE_MG_DL - 1.0).toString()
        viewModel.onValueChanged(text)
        viewModel.onSaveClicked()
        advanceUntilIdle()
        val confirmation = assertNotNull(viewModel.state.value.pendingOutOfRange)
        assertEquals("30\u2013500\u00A0mg/dL", confirmation.rangeText)
        assertTrue(repository.saved.isEmpty())
        assertEquals(issuedBefore + 1, idGenerator.issued.size)
        assertFalse(viewModel.state.value.isSaving)
        viewModel.onOutOfRangeDismissed()
        assertNull(viewModel.state.value.pendingOutOfRange)
        assertEquals(text, viewModel.state.value.valueText)
        assertTrue(repository.saved.isEmpty())
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(issuedBefore + 2, idGenerator.issued.size)
        assertNotEquals(idGenerator.issued[issuedBefore], idGenerator.issued[issuedBefore + 1])
        viewModel.onOutOfRangeConfirmed()
        advanceUntilIdle()
        val saved = repository.saved.single()
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, saved.status)
        assertEquals(MIN_PLAUSIBLE_MG_DL - 1.0, saved.value.mgDl)
        assertEquals(issuedBefore + 3, idGenerator.issued.size)
        assertNull(viewModel.state.value.pendingOutOfRange)
        assertEquals("", viewModel.state.value.valueText)
    }

    @Test
    fun aStorageFailureShowsTheBannerKeepsTheInputAndIsNotLoggedTwice() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        repository.saveFailure = IllegalStateException("disk full")
        val logger = FakeLogger()
        val viewModel = createViewModel(repository = repository, logger = logger)
        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 1, 2))
        viewModel.onTimeSelected(LocalTime.of(7, 5))
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.saveErrorVisible)
        assertEquals("124", viewModel.state.value.valueText)
        assertEquals(LocalDate.of(2026, 1, 2), viewModel.state.value.selectedDate)
        assertEquals(LocalTime.of(7, 5), viewModel.state.value.selectedTime)
        assertFalse(viewModel.state.value.isSaving)
        assertEquals(1, logger.records.size)
        assertEquals("diary.glucose_write_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAsARedactedErrorWithoutHealthData() = runViewModelTest {
        val idGenerator = FakeIdGenerator(failureOnCall = 3, failureMessage = "124 mg/dL")
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository = FakeGlucoseRepository(),
            idGenerator = idGenerator,
            logger = logger,
        )
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.saveErrorVisible)
        assertEquals("124", viewModel.state.value.valueText)
        val record = logger.records.single()
        assertEquals("ui.manual_glucose_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued[1], record.traceId.value)
        val error = assertNotNull(record.error)
        assertTrue(error.typeName.endsWith("IllegalStateException"))
        assertFalse(error.stackTrace.contains("124"))
    }

    @Test
    fun marksTheSaveInProgressUntilTheServiceReturns() = runViewModelTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeGlucoseRepository()
        repository.saveGate = gate
        val viewModel = createViewModel(repository = repository)
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        runCurrent()
        assertTrue(viewModel.state.value.isSaving)
        assertEquals("124", viewModel.state.value.valueText)
        viewModel.onSaveClicked()
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isSaving)
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun convertsBackdatedLocalTimesThroughTheZoneRulesAcrossTheSpringDstChange() = runViewModelTest {
        val converter = DeviceZoneLocalDateTimeConverter(ZoneId.of("Europe/Warsaw"))
        val clock = FakeClock(
            LocalDateTime.of(2026, 7, 1, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            offsetSeconds = 2 * 3_600,
        )
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(clock = clock, repository = repository, converter = converter)
        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 3, 29))
        viewModel.onTimeSelected(LocalTime.of(1, 59))
        viewModel.onSaveClicked()
        advanceUntilIdle()
        viewModel.onDateSelected(LocalDate.of(2026, 3, 29))
        viewModel.onTimeSelected(LocalTime.of(3, 0))
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(3_600, repository.saved[0].eventTime.utcOffsetSeconds)
        assertEquals(7_200, repository.saved[1].eventTime.utcOffsetSeconds)
    }

    @Test
    fun loadsReadingsNewestFirstWithFormattedValuesAndTheOutOfRangeMarker() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        val newestEpochMs = LocalDateTime.of(2026, 12, 13, 12, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        repository.emit(
            listOf(
                reading("a", 1_000L, GlucosePlausibilityStatus.OK),
                reading("c", newestEpochMs, GlucosePlausibilityStatus.OUT_OF_RANGE),
                reading("b", newestEpochMs, GlucosePlausibilityStatus.OK),
            ),
        )
        val viewModel = createViewModel(repository = repository)
        advanceUntilIdle()
        val rows = (viewModel.state.value.readings as ManualGlucoseListState.Loaded).rows
        assertEquals(listOf("c", "b", "a"), rows.map { it.id })
        assertEquals("124\u00A0mg/dL", rows.first().valueText)
        assertTrue(rows.first().isOutOfRange)
        assertFalse(rows.last().isOutOfRange)
        val parsedTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.ENGLISH)
            .parse(rows.first().eventTimeText, LocalDateTime::from)
        assertEquals(LocalDateTime.of(2026, 12, 13, 14, 30), parsedTime)
    }

    @Test
    fun anEmptyLoadIsShownAndASavedReadingAppearsOnceFromTheObservation() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(repository = repository)
        advanceUntilIdle()
        assertEquals(ManualGlucoseListState.Loaded(emptyList()), viewModel.state.value.readings)
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        val rows = (viewModel.state.value.readings as ManualGlucoseListState.Loaded).rows
        assertEquals(1, rows.size)
        assertEquals("124\u00A0mg/dL", rows.single().valueText)
    }

    @Test
    fun aLoadFailureIsLoggedPerAttemptWithThatTraceAndRetryUsesANewOne() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("read failed")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository = repository, logger = logger, idGenerator = idGenerator)
        advanceUntilIdle()
        assertEquals(ManualGlucoseListState.Error, viewModel.state.value.readings)
        val first = logger.records.single()
        assertEquals("ui.manual_glucose_list_failed", first.eventCode.value)
        assertEquals(Severity.ERROR, first.severity)
        assertEquals(idGenerator.issued[0], first.traceId.value)
        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertEquals(2, logger.records.size)
        assertEquals(idGenerator.issued[1], logger.records[1].traceId.value)
        assertNotEquals(first.traceId, logger.records[1].traceId)
        assertEquals(ManualGlucoseListState.Error, viewModel.state.value.readings)
    }

    @Test
    fun aListLoadFailureLeavesTheEnteredValueDateAndTimeUntouched() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("read failed")
        val viewModel = createViewModel(repository = repository)
        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 1, 2))
        viewModel.onTimeSelected(LocalTime.of(7, 5))
        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertEquals(ManualGlucoseListState.Error, viewModel.state.value.readings)
        assertEquals("124", viewModel.state.value.valueText)
        assertEquals(LocalDate.of(2026, 1, 2), viewModel.state.value.selectedDate)
        assertEquals(LocalTime.of(7, 5), viewModel.state.value.selectedTime)
        assertNull(viewModel.state.value.validationError)
        assertFalse(viewModel.state.value.saveErrorVisible)
    }

    @Test
    fun aCancelledSaveResetsTheSavingFlagAndLogsNothing() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        repository.saveFailure = CancellationException("cancelled during the save")
        val logger = FakeLogger()
        val viewModel = createViewModel(repository = repository, logger = logger)
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isSaving)
        assertFalse(viewModel.state.value.saveErrorVisible)
        assertEquals("124", viewModel.state.value.valueText)
        assertTrue(logger.records.isEmpty())
    }

    private fun reading(id: String, epochMs: Long, status: GlucosePlausibilityStatus): GlucoseReading =
        GlucoseReading(
            id = id,
            value = GlucoseValue.fromMgDl(124.0),
            status = status,
            eventTime = EventTime(epochMs, utcOffsetSeconds = 2 * 3_600),
            source = SourceId.MANUAL,
            externalId = null,
            updatedAtMs = 0L,
        )

    private fun createViewModel(
        clock: FakeClock = FakeClock(0L),
        repository: FakeGlucoseRepository = FakeGlucoseRepository(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
        logger: FakeLogger = FakeLogger(),
        converter: LocalDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
    ): ManualGlucoseViewModel {
        val display = ManualGlucoseDisplay(
            unit = DisplayUnit.MG_DL,
            formatter = GlucoseFormatter(Locale.ENGLISH, UnitLabels(mgDl = "mg/dL", mmolL = "mmol/L")),
        )
        return ManualGlucoseViewModel(
            GlucoseEntryService(repository, clock, idGenerator, logger),
            ObserveGlucoseReadingsUseCase(repository),
            idGenerator,
            logger,
            ManualGlucoseTime(clock, converter),
            display,
        )
    }

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try { block() } finally { Dispatchers.resetMain() }
    }
}
