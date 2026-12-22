package com.ddiary.ui.screen.history

import com.ddiary.ui.screen.manualglucose.FakeClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryAirShotViewModelTest {
    private val now = historyEpochMs(2026, 12, 14, 12, 0)
    private val dayMs = 24 * 60 * 60 * 1_000L

    private fun viewModel(
        insulin: HistoryFakeInsulinRepository,
        glucose: HistoryFakeGlucoseRepository = HistoryFakeGlucoseRepository(),
    ) = createHistoryViewModel(
        fakes = HistoryFakes(glucose = glucose, insulin = insulin),
        clock = FakeClock(epochMs = now),
    )

    private fun ids(viewModel: HistoryViewModel) =
        viewModel.state.value.days.flatMap { day -> day.rows.map { it.id } }

    @Test
    fun airShotsAreHiddenUntilTheChipIsOnAndAnUnmarkedSmallDoseStays() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("air", now - 60_000L, doseUnits = 2.0).copy(isAirShot = true),
                    historyInsulin("small", now - 120_000L, doseUnits = 0.5),
                ),
            )
        }
        val viewModel = viewModel(insulin)
        advanceUntilIdle()
        assertEquals(listOf("small"), ids(viewModel))
        assertTrue(viewModel.state.value.hasAirShots)
        assertFalse(viewModel.state.value.showAirShots)

        viewModel.onShowAirShotsChanged(true)
        advanceUntilIdle()
        assertEquals(listOf("air", "small"), ids(viewModel))
        assertTrue(viewModel.state.value.showAirShots)

        viewModel.onShowAirShotsChanged(false)
        advanceUntilIdle()
        assertEquals(listOf("small"), ids(viewModel))
    }

    @Test
    fun noChipWhenTheLoadedDaysHoldNoAirShot() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(listOf(historyInsulin("small", now - 60_000L, doseUnits = 0.5)))
        }
        val viewModel = viewModel(insulin)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.hasAirShots)
    }

    @Test
    fun aPageHoldingOnlyAirShotsKeepsPagingAndNeverShowsTheEmptyHistory() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("old", now - 15 * dayMs)))
        }
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(listOf(historyInsulin("air", now - 60_000L).copy(isAirShot = true)))
        }
        val viewModel = viewModel(insulin, glucose)
        advanceUntilIdle()
        assertEquals(listOf("old"), ids(viewModel))
        assertFalse(viewModel.state.value.hasMore)
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun anAirShotOnlyPageAfterAVisibleOneLeavesPagingToContinue() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("first", now - dayMs), historyGlucose("last", now - 15 * dayMs)))
        }
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(listOf(historyInsulin("air", now - 8 * dayMs).copy(isAirShot = true)))
        }
        val viewModel = viewModel(insulin, glucose)
        advanceUntilIdle()
        assertEquals(listOf("first"), ids(viewModel))
        assertTrue(viewModel.state.value.hasMore)

        viewModel.onLoadEarlier()
        advanceUntilIdle()
        assertEquals(listOf("first", "last"), ids(viewModel))
        assertFalse(viewModel.state.value.hasMore)
        assertFalse(viewModel.state.value.isLoadingEarlier)
    }

    @Test
    fun searchHidesAirShotsWithTheChipOffAndFindsThemWithTheChipOn() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("air", now - 60_000L).copy(isAirShot = true),
                    historyInsulin("real", now - 120_000L),
                ),
            )
        }
        val viewModel = viewModel(insulin)
        advanceUntilIdle()
        viewModel.onSearchQueryChanged("fiasp")
        advanceUntilIdle()
        assertEquals(listOf("real"), ids(viewModel))

        viewModel.onShowAirShotsChanged(true)
        advanceUntilIdle()
        assertEquals(listOf("air", "real"), ids(viewModel))
    }

    @Test
    fun aSearchThatFindsOnlyAnOlderAirShotStillOffersTheChip() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("first", now - dayMs)))
        }
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(listOf(historyInsulin("air", now - 15 * dayMs).copy(isAirShot = true)))
        }
        val viewModel = viewModel(insulin, glucose)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.hasAirShots)

        viewModel.onSearchQueryChanged("fiasp")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.hasAirShots)
    }
}
