package com.ddiary.ui.screen.settings

import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.composer.InsulinValidationError
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class BasalScheduleViewModelTest {
    @Test
    fun defaultsToOffWithEmptyDoseAndTheDefaultBasalInsulin() = runBasalTest {
        val viewModel = createBasalScheduleViewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(BasalFrequency.OFF, state.frequency)
        assertNull(state.firstTime)
        assertNull(state.secondTime)
        assertEquals("", state.firstDoseText)
        assertEquals("", state.secondDoseText)
        assertEquals("lantus", state.insulinId)
        assertEquals(listOf("lantus", "tresiba"), state.basalInsulins.map { it.id })
        assertTrue(state.isValid)
        assertNull(state.firstDoseError)
        assertNull(state.secondDoseError)
        assertFalse(state.timesTooClose)
    }

    @Test
    fun saveBeforeLoadDoesNothingAndDoesNotCallTheSaveUseCase() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository)
        assertFalse(viewModel.state.value.isLoaded)

        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "14")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onSaveClicked()

        advanceUntilIdle()
        assertEquals(BasalFrequency.OFF, viewModel.state.value.frequency)
        assertTrue(viewModel.state.value.isLoaded)
        assertTrue(repository.saved.isEmpty(), "Save before load must not write")
    }

    @Test
    fun beforeLoadInputsAreIgnoredAndBackNeverShowsTheDiscardDialog() = runBasalTest {
        val schedule = BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0))))
        val viewModel = createBasalScheduleViewModel(scheduleRepository = BasalScheduleFakeRepository(schedule))
        assertFalse(viewModel.state.value.isLoaded)

        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "14")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onInsulinClicked()
        viewModel.onInsulinSelected("lantus")

        assertFalse(viewModel.onBackRequested())
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(BasalFrequency.OFF, viewModel.state.value.frequency)
        assertNull(viewModel.state.value.firstTime)

        advanceUntilIdle()
        assertTrue(viewModel.state.value.isLoaded)
        assertEquals(BasalFrequency.ONCE, viewModel.state.value.frequency)
        assertEquals("tresiba", viewModel.state.value.insulinId)
    }

    @Test
    fun onceRequiresATimeAndAValidDoseBeforeSaving() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository)
        advanceUntilIdle()

        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        assertFalse(viewModel.state.value.isValid)
        assertEquals(InsulinValidationError.REQUIRED, viewModel.state.value.firstDoseError)

        viewModel.onDoseTextChanged(1, "14")
        assertFalse(viewModel.state.value.isValid, "a missing time keeps Save disabled")

        viewModel.onDoseTimeClicked(1)
        assertEquals(1, viewModel.state.value.timePickerDose)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        assertNull(viewModel.state.value.timePickerDose)
        assertEquals(LocalTime.of(15, 0), viewModel.state.value.firstTime)
        assertTrue(viewModel.state.value.isValid)

        viewModel.onSaveClicked()
        advanceUntilIdle()
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun doseErrorsFollowTheInsulinDoseParser() = runBasalTest {
        val viewModel = createBasalScheduleViewModel()
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))

        viewModel.onDoseTextChanged(1, "abc")
        assertEquals(InsulinValidationError.NOT_A_NUMBER, viewModel.state.value.firstDoseError)
        assertFalse(viewModel.state.value.isValid)

        viewModel.onDoseTextChanged(1, "0")
        assertEquals(InsulinValidationError.NOT_POSITIVE, viewModel.state.value.firstDoseError)
        assertFalse(viewModel.state.value.isValid)

        viewModel.onDoseTextChanged(1, "-2,5")
        assertEquals(InsulinValidationError.NOT_POSITIVE, viewModel.state.value.firstDoseError)

        viewModel.onDoseTextChanged(1, "13,75")
        assertNull(viewModel.state.value.firstDoseError)
        assertTrue(viewModel.state.value.isValid)
    }

    @Test
    fun twoTimesMustBeAtLeastTwoHoursApartAroundTheClock() = runBasalTest {
        val viewModel = createBasalScheduleViewModel()
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.TWICE)
        viewModel.onDoseTextChanged(1, "14")
        viewModel.onDoseTextChanged(2, "10")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(16, 59))
        assertTrue(viewModel.state.value.timesTooClose)
        assertFalse(viewModel.state.value.isValid)

        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(17, 0))
        assertFalse(viewModel.state.value.timesTooClose)
        assertTrue(viewModel.state.value.isValid, "exactly 2 hours apart is allowed")

        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(23, 0))
        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(1, 0))
        assertFalse(viewModel.state.value.timesTooClose)
        assertTrue(viewModel.state.value.isValid, "23:00 and 01:00 are 2 hours apart across midnight")

        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(23, 30))
        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(1, 0))
        assertTrue(viewModel.state.value.timesTooClose)
        assertFalse(viewModel.state.value.isValid)

        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(23, 30))
        assertTrue(viewModel.state.value.timesTooClose, "equal times are too close")
    }

    @Test
    fun saveMapsToBasalScheduleWithTheTypedDoseUnchanged() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository)
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "13.75")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val saved = repository.saved.single()
        assertEquals(BasalSchedule("lantus", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75)))), saved)
        assertEquals(13.75, saved!!.doses.single().standardDose.units)
        assertFalse(viewModel.onBackRequested(), "a saved form is clean")
    }

    @Test
    fun twiceSavesBothDosesInMinuteOrder() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository)
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.TWICE)
        viewModel.onDoseTextChanged(1, "14")
        viewModel.onDoseTextChanged(2, "10")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onDoseTimeClicked(2)
        viewModel.onDoseTimeSelected(LocalTime.of(3, 0))

        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(
            BasalSchedule(
                "lantus",
                listOf(
                    ScheduledBasalDose(3 * 60, InsulinUnits(10.0)),
                    ScheduledBasalDose(15 * 60, InsulinUnits(14.0)),
                ),
            ),
            repository.saved.single(),
        )
    }

    @Test
    fun offSavesNull() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository)
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "14")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onFrequencySelected(BasalFrequency.OFF)

        viewModel.onSaveClicked()
        advanceUntilIdle()

        assertEquals(listOf<BasalSchedule?>(null), repository.saved)
    }

    @Test
    fun aStorageFailureKeepsTheFormAndShowsTheBanner() = runBasalTest {
        val repository = BasalScheduleFakeRepository()
        val logger = FakeLogger()
        val viewModel = createBasalScheduleViewModel(scheduleRepository = repository, logger = logger)
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "13.75")
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        repository.failure = IllegalStateException("disk full")

        viewModel.onSaveClicked()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.saveError)
        assertFalse(state.isSaving)
        assertEquals("13.75", state.firstDoseText)
        assertEquals(LocalTime.of(15, 0), state.firstTime)
        assertEquals(BasalFrequency.ONCE, state.frequency)
        assertTrue(repository.saved.isEmpty())
        assertEquals("diary.basal_schedule_write_failed", logger.records.single().eventCode.value)
    }

    @Test
    fun aHiddenInsulinIsExcludedAndTheDefaultIsTheFirstBuiltInBasal() = runBasalTest {
        val catalog = CatalogFakeRepository(
            listOf(
                catalogEntry("hidden", "Hidden", InsulinCategory.BASAL).copy(isHidden = true),
                catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
                catalogEntry("tresiba", "Tresiba", InsulinCategory.BASAL),
                catalogEntry("custom", "Custom basal", InsulinCategory.BASAL, isBuiltIn = false),
            ),
        )
        val viewModel = createBasalScheduleViewModel(catalogRepository = catalog)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("tresiba", "custom"), state.basalInsulins.map { it.id })
        assertEquals("tresiba", state.insulinId)

        viewModel.onInsulinClicked()
        assertTrue(viewModel.state.value.insulinPickerVisible)
        viewModel.onInsulinSelected("custom")
        assertEquals("custom", viewModel.state.value.insulinId)
        assertFalse(viewModel.state.value.insulinPickerVisible)
    }

    @Test
    fun aHiddenCurrentInsulinStaysInThePickerListUntilAnotherIsPicked() = runBasalTest {
        val catalog = CatalogFakeRepository(
            listOf(
                catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
                catalogEntry("lantus", "Lantus", InsulinCategory.BASAL),
                catalogEntry("tresiba", "Tresiba", InsulinCategory.BASAL),
                catalogEntry("hidden", "Hidden basal", InsulinCategory.BASAL, isBuiltIn = false)
                    .copy(isHidden = true),
            ),
        )
        val schedule = BasalSchedule("hidden", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0))))
        val viewModel = createBasalScheduleViewModel(
            scheduleRepository = BasalScheduleFakeRepository(schedule),
            catalogRepository = catalog,
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("hidden", state.insulinId)
        assertEquals(listOf("lantus", "tresiba", "hidden"), state.basalInsulins.map { it.id })

        viewModel.onInsulinClicked()
        viewModel.onInsulinSelected("lantus")
        assertEquals("lantus", viewModel.state.value.insulinId)
        assertEquals(listOf("lantus", "tresiba"), viewModel.state.value.basalInsulins.map { it.id })
    }

    @Test
    fun aSavedSchedulePrefillsTheForm() = runBasalTest {
        val schedule = BasalSchedule(
            insulinId = "tresiba",
            doses = listOf(
                ScheduledBasalDose(3 * 60, InsulinUnits(10.0)),
                ScheduledBasalDose(15 * 60, InsulinUnits(14.0)),
            ),
        )
        val viewModel = createBasalScheduleViewModel(scheduleRepository = BasalScheduleFakeRepository(schedule))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(BasalFrequency.TWICE, state.frequency)
        assertEquals(LocalTime.of(3, 0), state.firstTime)
        assertEquals(LocalTime.of(15, 0), state.secondTime)
        assertEquals("10", state.firstDoseText)
        assertEquals("14", state.secondDoseText)
        assertEquals("tresiba", state.insulinId)
        assertTrue(state.isLoaded)
        assertTrue(state.isValid)
        assertFalse(viewModel.onBackRequested(), "an untouched saved schedule is clean")
    }

    @Test
    fun cancellingTheTimePickerKeepsThePreviousTime() = runBasalTest {
        val viewModel = createBasalScheduleViewModel()
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTimeClicked(1)
        viewModel.onDoseTimeSelected(LocalTime.of(15, 0))
        viewModel.onDoseTimeClicked(1)
        viewModel.onPickerDismissed()

        assertNull(viewModel.state.value.timePickerDose)
        assertEquals(LocalTime.of(15, 0), viewModel.state.value.firstTime)
    }

    @Test
    fun leavingWithUnsavedChangesShowsTheDiscardDialogAndDiscardRestoresTheOpeningValues() = runBasalTest {
        val viewModel = createBasalScheduleViewModel()
        val effects = mutableListOf<BasalScheduleUiEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.effects.collect { effects += it }
        }
        advanceUntilIdle()
        viewModel.onFrequencySelected(BasalFrequency.ONCE)
        viewModel.onDoseTextChanged(1, "14")

        assertTrue(viewModel.onBackRequested())
        assertTrue(viewModel.state.value.discardDialogVisible)
        viewModel.onDiscardDecision(keepEditing = true)
        assertFalse(viewModel.state.value.discardDialogVisible)

        assertTrue(viewModel.onBackRequested())
        viewModel.onDiscardDecision(keepEditing = false)
        advanceUntilIdle()

        assertEquals(BasalFrequency.OFF, viewModel.state.value.frequency)
        assertEquals("", viewModel.state.value.firstDoseText)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertEquals(listOf<BasalScheduleUiEffect>(BasalScheduleUiEffect.NavigateBack), effects)
    }

    private fun runBasalTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
