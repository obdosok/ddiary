package com.ddiary.ui.screen.settings

import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class InsulinCatalogViewModelTest {
    @Test
    fun groupsVisibleInsulinsByTypeInCatalogOrder() = runCatalogTest {
        val repository = CatalogFakeRepository()
        val viewModel = InsulinCatalogViewModel(ObserveInsulinCatalogUseCase(repository))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("Fiasp"), state.bolus.map { it.name })
        assertEquals(listOf("Lantus", "Tresiba"), state.basal.map { it.name })
    }

    @Test
    fun hiddenInsulinsAreNotListed() = runCatalogTest {
        val repository = CatalogFakeRepository(
            listOf(
                catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
                catalogEntry("hidden", "Hidden Bolus", InsulinCategory.BOLUS).copy(isHidden = true),
                catalogEntry("custom", "Custom", InsulinCategory.BOLUS, isBuiltIn = false),
            ),
        )
        val viewModel = InsulinCatalogViewModel(ObserveInsulinCatalogUseCase(repository))
        advanceUntilIdle()

        assertEquals(listOf("Fiasp", "Custom"), viewModel.state.value.bolus.map { it.name })
        assertEquals(emptyList(), viewModel.state.value.basal)

        repository.emit(repository.entries.value.map { if (it.id == "custom") it.copy(isHidden = true) else it })
        advanceUntilIdle()
        assertEquals(listOf("Fiasp"), viewModel.state.value.bolus.map { it.name })
    }

    @Test
    fun settingsSummaryUsesTheFirstTwoVisibleNamesAndTheRestCount() = runCatalogTest {
        val repository = CatalogFakeRepository()
        val viewModel = createSettingsViewModel(repository)
        advanceUntilIdle()

        assertEquals(listOf("Fiasp", "Lantus", "Tresiba"), viewModel.state.value.visibleInsulinNames)
    }

    @Test
    fun settingsSummaryExcludesHiddenInsulinsFromNamesAndCount() = runCatalogTest {
        val repository = CatalogFakeRepository(
            listOf(
                catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS),
                catalogEntry("tresiba", "Tresiba", InsulinCategory.BASAL),
                catalogEntry("hidden", "Hidden", InsulinCategory.BOLUS).copy(isHidden = true),
                catalogEntry("lantus", "Lantus", InsulinCategory.BASAL),
            ),
        )
        val viewModel = createSettingsViewModel(repository)
        advanceUntilIdle()

        val names = viewModel.state.value.visibleInsulinNames
        assertEquals(listOf("Fiasp", "Tresiba", "Lantus"), names)
        assertEquals(1, names.drop(2).size)
    }

    @Test
    fun settingsSummaryUpdatesWhenTheCatalogEmitsAgain() = runCatalogTest {
        val repository = CatalogFakeRepository(
            listOf(catalogEntry("fiasp", "Fiasp", InsulinCategory.BOLUS)),
        )
        val viewModel = createSettingsViewModel(repository)
        advanceUntilIdle()
        assertEquals(listOf("Fiasp"), viewModel.state.value.visibleInsulinNames)

        repository.emit(
            repository.entries.value + catalogEntry("tresiba", "Tresiba", InsulinCategory.BASAL),
        )
        advanceUntilIdle()
        assertEquals(listOf("Fiasp", "Tresiba"), viewModel.state.value.visibleInsulinNames)

        repository.emit(
            repository.entries.value.map { entry ->
                if (entry.id == "fiasp") entry.copy(isHidden = true) else entry
            },
        )
        advanceUntilIdle()
        assertEquals(listOf("Tresiba"), viewModel.state.value.visibleInsulinNames)
    }

    private fun createSettingsViewModel(repository: CatalogFakeRepository): SettingsViewModel =
        SettingsViewModel(
            observeDisplayUnit = com.ddiary.diary.ObserveDisplayUnitUseCase(SettingsFakeRepository()),
            updateDisplayUnit = com.ddiary.diary.UpdateDisplayUnitUseCase(
                repository = SettingsFakeRepository(),
                clock = com.ddiary.ui.screen.manualglucose.FakeClock(1_700_000_000_000L),
                logger = com.ddiary.ui.screen.manualglucose.FakeLogger(),
            ),
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(repository),
            idGenerator = com.ddiary.ui.screen.manualglucose.FakeIdGenerator(),
            observeBasalSchedule = com.ddiary.diary.ObserveBasalScheduleUseCase(BasalScheduleFakeRepository()),
        )

    private fun runCatalogTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }
}
