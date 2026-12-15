package com.ddiary.ui.screen.settings

import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.UpdateDisplayUnitUseCase
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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
class SettingsViewModelTest {
    @Test
    fun observesTheStoredUnit() = runSettingsTest {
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
    fun aFailedWriteKeepsThePreviousUnitAndSetsTheErrorWithOneTraceIdPerTap() = runSettingsTest {
        val repository = SettingsFakeRepository()
        repository.failure = IllegalStateException("disk failed")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(repository, logger, idGenerator)
        advanceUntilIdle()

        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()
        assertEquals(DisplayUnit.MG_DL, viewModel.state.value.displayUnit)
        assertTrue(viewModel.state.value.saveError)
        assertTrue(repository.saved.isEmpty())
        assertEquals("diary.setting_write_failed", logger.records.single().eventCode.value)
        assertEquals(idGenerator.issued[0], logger.records.single().traceId.value)

        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()
        assertEquals(2, logger.records.size)
        assertEquals(idGenerator.issued[1], logger.records[1].traceId.value)
        assertNotEquals(logger.records[0].traceId, logger.records[1].traceId)
        assertEquals(DisplayUnit.MG_DL, viewModel.state.value.displayUnit)
        assertTrue(viewModel.state.value.saveError)
    }

    @Test
    fun theErrorClearsOnTheNextSuccessfulChange() = runSettingsTest {
        val repository = SettingsFakeRepository()
        repository.failure = IllegalStateException("disk failed")
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.saveError)

        repository.failure = null
        viewModel.onDisplayUnitSelected(DisplayUnit.MMOL_L)
        advanceUntilIdle()

        assertEquals(DisplayUnit.MMOL_L, viewModel.state.value.displayUnit)
        assertFalse(viewModel.state.value.saveError)
    }

    private fun createViewModel(
        repository: SettingsFakeRepository,
        logger: FakeLogger = FakeLogger(),
        idGenerator: FakeIdGenerator = FakeIdGenerator(),
    ): SettingsViewModel = SettingsViewModel(
        observeDisplayUnit = ObserveDisplayUnitUseCase(repository),
        updateDisplayUnit = UpdateDisplayUnitUseCase(
            repository = repository,
            clock = FakeClock(epochMs = 1_700_000_000_000L),
            logger = logger,
        ),
        idGenerator = idGenerator,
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
