package com.ddiary.ui.screen.settings

import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.ObserveBasalScheduleUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Test
    fun loadsTheStoredUnitIntoTheInitialState() = runSettingsTest {
        val viewModel = createViewModel(SettingsFakeRepository(initial = DisplayUnit.MMOL_L))
        advanceUntilIdle()

        assertEquals(DisplayUnit.MMOL_L, viewModel.state.value.displayUnit)
        assertFalse(viewModel.state.value.saveError)
    }

    @Test
    fun selectingAUnitCallsTheUseCaseAndFollowsTheObservedUnit() = runSettingsTest {
        val repository = SettingsFakeRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()

        assertEquals(listOf(DisplayUnit.MMOL_L), repository.saved)
        assertEquals(DisplayUnit.MMOL_L, viewModel.state.value.displayUnit)
        assertFalse(viewModel.state.value.saveError)
    }

    @Test
    fun aFailedWriteKeepsThePreviousUnitSetsTheErrorWithOneTraceIdPerTapAndClearsOnSuccess() =
        runSettingsTest {
            val repository = SettingsFakeRepository(initial = DisplayUnit.MMOL_L)
            repository.failure = IllegalStateException("disk failed")
            val logger = FakeLogger()
            val idGenerator = FakeIdGenerator()
            val viewModel = createViewModel(repository, logger, idGenerator)
            advanceUntilIdle()

            viewModel.onDisplayUnitSelected(DisplayUnit.MG_DL)
            advanceUntilIdle()
            assertEquals(DisplayUnit.MMOL_L, viewModel.state.value.displayUnit)
            assertTrue(viewModel.state.value.saveError)
            assertTrue(repository.saved.isEmpty())
            assertEquals("diary.setting_write_failed", logger.records.single().eventCode.value)
            assertEquals(idGenerator.issued[0], logger.records.single().traceId.value)

            viewModel.onDisplayUnitSelected(DisplayUnit.MG_DL)
            advanceUntilIdle()
            assertEquals(2, logger.records.size)
            assertEquals(idGenerator.issued[1], logger.records[1].traceId.value)
            assertNotEquals(logger.records[0].traceId, logger.records[1].traceId)
            assertEquals(DisplayUnit.MMOL_L, viewModel.state.value.displayUnit)
            assertTrue(viewModel.state.value.saveError)

            repository.failure = null
            viewModel.onDisplayUnitSelected(DisplayUnit.MG_DL)
            advanceUntilIdle()
            assertEquals(DisplayUnit.MG_DL, viewModel.state.value.displayUnit)
            assertFalse(viewModel.state.value.saveError)
        }

    @Test
    fun aCancellationExceptionIsNotTurnedIntoTheSaveError() = runSettingsTest {
        val repository = SettingsFakeRepository()
        repository.failure = CancellationException("cancelled")
        val logger = FakeLogger()
        val viewModel = createViewModel(repository, logger)
        advanceUntilIdle()

        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()

        assertEquals(DisplayUnit.MG_DL, viewModel.state.value.displayUnit)
        assertFalse(viewModel.state.value.saveError)
        assertTrue(repository.saved.isEmpty())
        assertTrue(logger.records.isEmpty())
    }

    @Test
    fun observesTheBasalScheduleForTheSummaryRow() = runSettingsTest {
        val scheduleRepository = BasalScheduleFakeRepository()
        val viewModel = createViewModel(
            SettingsFakeRepository(),
            scheduleRepository = scheduleRepository,
        )
        advanceUntilIdle()
        assertNull(viewModel.state.value.basalSchedule)

        val schedule = BasalSchedule(
            "tresiba",
            listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0))),
        )
        scheduleRepository.emit(schedule)
        advanceUntilIdle()

        assertEquals(schedule, viewModel.state.value.basalSchedule)
    }

    private fun createViewModel(
        repository: SettingsFakeRepository,
        logger: FakeLogger = FakeLogger(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
        scheduleRepository: BasalScheduleFakeRepository = BasalScheduleFakeRepository(),
    ): SettingsViewModel = SettingsViewModel(
        observeDisplayUnit = ObserveDisplayUnitUseCase(repository),
        updateDisplayUnit = UpdateDisplayUnitUseCase(
            repository = repository,
            clock = FakeClock(epochMs = 1_700_000_000_000L),
            logger = logger,
        ),
        idGenerator = idGenerator,
        observeInsulinCatalog = ObserveInsulinCatalogUseCase(CatalogFakeRepository()),
        observeBasalSchedule = ObserveBasalScheduleUseCase(scheduleRepository),
    )

    private fun runSettingsTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
