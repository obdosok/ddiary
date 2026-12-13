package com.ddiary.ui.screen.manualglucose

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseEntryService
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.MAX_PLAUSIBLE_MG_DL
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
            viewModel.onValueChanged(text)
            viewModel.onSaveClicked()
            advanceUntilIdle()
            assertEquals(expected, viewModel.state.value.validationError, "input '$text'")
            assertTrue(repository.saved.isEmpty(), "input '$text'")
            assertTrue(idGenerator.issued.isEmpty(), "input '$text'")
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
        val effects = collectEffects(viewModel)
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
        assertEquals(listOf(ManualGlucoseUiEffect.Saved), effects)
        assertEquals("", viewModel.state.value.valueText)
        assertEquals(LocalDate.of(2026, 12, 13), viewModel.state.value.selectedDate)
        assertEquals(LocalTime.of(14, 0), viewModel.state.value.selectedTime)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun showsTheNeutralRangeConfirmationWithoutWritingAndReusesTheSameTraceOnConfirm() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository = repository, idGenerator = idGenerator)
        viewModel.onValueChanged((MIN_PLAUSIBLE_MG_DL - 1.0).toString())
        viewModel.onSaveClicked()
        advanceUntilIdle()

        val confirmation = assertNotNull(viewModel.state.value.pendingOutOfRange)
        assertEquals("30\u2013500\u00A0mg/dL", confirmation.rangeText)
        assertTrue(repository.saved.isEmpty())
        assertEquals(1, idGenerator.issued.size)
        assertFalse(viewModel.state.value.isSaving)

        viewModel.onOutOfRangeConfirmed()
        advanceUntilIdle()

        val saved = repository.saved.single()
        assertEquals(GlucosePlausibilityStatus.OUT_OF_RANGE, saved.status)
        assertEquals(MIN_PLAUSIBLE_MG_DL - 1.0, saved.value.mgDl)
        assertEquals(2, idGenerator.issued.size)
        assertNull(viewModel.state.value.pendingOutOfRange)
        assertEquals("", viewModel.state.value.valueText)
    }

    @Test
    fun dismissKeepsTheInputWritesNothingAndANewSaveTapGetsANewTrace() = runViewModelTest {
        val repository = FakeGlucoseRepository()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository = repository, idGenerator = idGenerator)
        val text = (MAX_PLAUSIBLE_MG_DL + 1.0).toString()
        viewModel.onValueChanged(text)
        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.pendingOutOfRange)

        viewModel.onOutOfRangeDismissed()
        assertNull(viewModel.state.value.pendingOutOfRange)
        assertEquals(text, viewModel.state.value.valueText)
        assertTrue(repository.saved.isEmpty())
        assertEquals(1, idGenerator.issued.size)

        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(2, idGenerator.issued.size)
        assertNotEquals(idGenerator.issued[0], idGenerator.issued[1])
        viewModel.onOutOfRangeConfirmed()
        advanceUntilIdle()
        assertEquals(3, idGenerator.issued.size)
        assertEquals(1, repository.saved.size)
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
        val idGenerator = FakeIdGenerator(failureOnCall = 2, failureMessage = "124 mg/dL")
        val logger = FakeLogger()
        val repository = FakeGlucoseRepository()
        val viewModel = createViewModel(repository = repository, idGenerator = idGenerator, logger = logger)
        viewModel.onValueChanged("124")
        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.saveErrorVisible)
        assertEquals("124", viewModel.state.value.valueText)
        val record = logger.records.single()
        assertEquals("ui.manual_glucose_save_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(idGenerator.issued.single(), record.traceId.value)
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
        val service = GlucoseEntryService(repository, clock, idGenerator, logger)
        return ManualGlucoseViewModel(service, clock, idGenerator, logger, converter, display)
    }

    private fun TestScope.collectEffects(viewModel: ManualGlucoseViewModel): List<ManualGlucoseUiEffect> {
        val effects = mutableListOf<ManualGlucoseUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.toList(effects)
        }
        return effects
    }

    private fun runViewModelTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
