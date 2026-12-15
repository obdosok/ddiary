package com.ddiary.ui.screen.history

import com.ddiary.common.LogEventCode
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySearchViewModelTest {
    @Test
    fun searchCoversAllHistoryMatchesFieldsAndClearingReturnsToThePagedList() = runHistoryTest {
        val now = historyEpochMs(2026, 12, 14, 15, 0)
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(
                listOf(
                    historyGlucose("recent", historyEpochMs(2026, 12, 14, 9, 10)),
                    historyGlucose("old", historyEpochMs(2026, 12, 1, 8, 0)),
                ),
            )
        }
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("bolus", historyEpochMs(2026, 12, 14, 13, 20)).copy(
                        injectionSite = InjectionSite.ABDOMEN,
                        source = SourceId.NFC_PEN,
                    ),
                ),
            )
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose, insulin = insulin),
            clock = FakeClock(epochMs = now),
        )
        advanceUntilIdle()
        assertOnlyIds(viewModel, "bolus", "recent")
        assertTrue(viewModel.state.value.hasMore)

        viewModel.onSearchQueryChanged("fingerstick")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "recent", "old")
        assertFalse(viewModel.state.value.hasMore)

        viewModel.onSearchQueryChanged("")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "bolus", "recent")
        assertTrue(viewModel.state.value.hasMore)

        viewModel.onSearchQueryChanged("abdomen")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "bolus")

        viewModel.onSearchQueryChanged("paste")
        advanceUntilIdle()
        val empty = viewModel.state.value
        assertEquals("paste", empty.searchQuery)
        assertTrue(empty.days.isEmpty())
        assertFalse(empty.isLoading)
        assertFalse(empty.loadError)
    }

    @Test
    fun searchFailureLogsOnceWithoutTheQueryAndRetryKeepsTheQuery() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("shown", historyEpochMs(2026, 12, 14, 9, 10))))
        }
        val logger = FakeLogger()
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(glucose = glucose), logger = logger)
        advanceUntilIdle()
        val shown = viewModel.state.value.days

        glucose.failure = IllegalStateException("disk failure pastexyz")
        viewModel.onSearchQueryChanged("pastexyz")
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError)
        assertEquals("pastexyz", failed.searchQuery)
        assertEquals(shown, failed.days)
        val record = logger.records.single()
        assertEquals(LogEventCode("ui.history_load_failed"), record.eventCode)
        assertFalse(record.toString().contains("pastexyz"))

        glucose.failure = null
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val recovered = viewModel.state.value
        assertFalse(recovered.loadError)
        assertEquals("pastexyz", recovered.searchQuery)
        assertTrue(recovered.days.isEmpty())
    }

    private fun assertOnlyIds(viewModel: HistoryViewModel, vararg ids: String) {
        val actual = viewModel.state.value.days.flatMap { day -> day.rows.map { it.id } }
        assertEquals(ids.toList(), actual)
    }
}
