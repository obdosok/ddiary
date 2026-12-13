package com.ddiary.ui.screen.manualglucose

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ManualGlucoseViewModelTest {
    @Test
    fun startsEmptyWithNowSelectedAndTheListLoading() = runViewModelTest {
        val epochMs = LocalDateTime.of(2026, 12, 13, 12, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        val viewModel = ManualGlucoseViewModel(FakeClock(epochMs, offsetSeconds = 2 * 3_600))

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
        val viewModel = ManualGlucoseViewModel(FakeClock(0L))

        viewModel.onValueChanged("124")
        viewModel.onDateSelected(LocalDate.of(2026, 1, 2))
        viewModel.onTimeSelected(LocalTime.of(7, 5))

        val state = viewModel.state.value

        assertEquals("124", state.valueText)
        assertEquals(LocalDate.of(2026, 1, 2), state.selectedDate)
        assertEquals(LocalTime.of(7, 5), state.selectedTime)
        assertNull(state.validationError)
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
