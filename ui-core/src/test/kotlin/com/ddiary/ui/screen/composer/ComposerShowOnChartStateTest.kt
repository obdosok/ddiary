package com.ddiary.ui.screen.composer

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
class ComposerShowOnChartStateTest {
    @Test
    fun showOnChartClosesACleanGlucoseEditorWithItsStoredTimeAndOffset() = runShowOnChartTest {
        val record = glucoseRecord(eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), 7_200))
        val viewModel = openGlucose(FakeGlucoseRepository(), record)

        val target = viewModel.onShowOnChart()

        assertEquals(record.eventTime, target)
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertNull(viewModel.onShowOnChart())
    }

    @Test
    fun showOnChartClosesACleanInsulinEditorWithItsStoredTimeAndOffset() = runShowOnChartTest {
        val record = insulinRecord(eventTime = EventTime(epochMs(2026, 12, 14, 9, 15), -18_000))
        val viewModel = openInsulin(FakeInsulinRepository(), record)

        val target = viewModel.onShowOnChart()

        assertEquals(record.eventTime, target)
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertNull(viewModel.onShowOnChart())
    }

    @Test
    fun showOnChartOnADirtyGlucoseEditorAsksToDiscardBeforeClosing() = runShowOnChartTest {
        val repository = FakeGlucoseRepository()
        val record = glucoseRecord(eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), 7_200))
        val viewModel = openGlucose(repository, record)
        viewModel.glucoseForm.onValueChanged("130")

        assertNull(viewModel.onShowOnChart())
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertEquals(record.eventTime, viewModel.onDiscardConfirmed())
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun showOnChartOnADirtyInsulinEditorAsksToDiscardBeforeClosing() = runShowOnChartTest {
        val repository = FakeInsulinRepository()
        val record = insulinRecord(eventTime = EventTime(epochMs(2026, 12, 14, 9, 15), -18_000))
        val viewModel = openInsulin(repository, record)
        viewModel.insulinForm.onDoseChanged("5")

        assertNull(viewModel.onShowOnChart())
        assertTrue(viewModel.state.value.isOpen)
        assertTrue(viewModel.state.value.discardDialogVisible)
        assertEquals(record.eventTime, viewModel.onDiscardConfirmed())
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(repository.updated.isEmpty())
    }

    @Test
    fun dismissingTheDiscardDialogClearsAPendingShowOnChart() = runShowOnChartTest {
        val record = glucoseRecord(eventTime = EventTime(epochMs(2026, 12, 14, 10, 30), 7_200))
        val viewModel = openGlucose(FakeGlucoseRepository(), record)
        viewModel.glucoseForm.onValueChanged("130")
        assertNull(viewModel.onShowOnChart())
        viewModel.onDiscardDismissed()
        assertFalse(viewModel.state.value.discardDialogVisible)
        assertTrue(viewModel.state.value.isOpen)

        assertTrue(viewModel.onDismissRequested())
        assertNull(viewModel.onDiscardConfirmed())
        assertFalse(viewModel.state.value.isOpen)
        assertFalse(viewModel.state.value.discardDialogVisible)
    }

    private suspend fun TestScope.openGlucose(
        repository: FakeGlucoseRepository,
        record: GlucoseReading,
    ): ComposerViewModel {
        repository.emit(listOf(record))
        val viewModel = createComposerViewModel(repository = repository)
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun TestScope.openInsulin(
        repository: FakeInsulinRepository,
        record: InsulinRecord,
    ): ComposerViewModel {
        repository.emitDoses(listOf(record))
        val viewModel = createComposerViewModel(insulin = InsulinFakes(repository = repository))
        viewModel.onEditOpened(record.id)
        advanceUntilIdle()
        return viewModel
    }

    private fun glucoseRecord(eventTime: EventTime): GlucoseReading = GlucoseReading(
        id = "g1",
        value = GlucoseValue.fromMgDl(124.0),
        status = GlucosePlausibilityStatus.OK,
        eventTime = eventTime,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun insulinRecord(eventTime: EventTime): InsulinRecord = InsulinRecord(
        id = "i1",
        insulinId = FIASP,
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(4.0),
        eventTime = eventTime,
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0,
    )

    private fun runShowOnChartTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            advanceUntilIdle()
            Dispatchers.resetMain()
        }
    }
}
