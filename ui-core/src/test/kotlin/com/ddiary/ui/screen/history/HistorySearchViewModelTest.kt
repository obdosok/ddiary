package com.ddiary.ui.screen.history

import com.ddiary.common.LogEventCode
import com.ddiary.diary.CustomInjectionSite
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
    fun searchReadingsFailureShowsBannerKeepsRowsAndLogsOnceWithoutQuery() = runHistoryTest {
        val query = "fingerstick"
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("shown", historyEpochMs(2026, 12, 14, 9, 10))))
        }
        val logger = FakeLogger()
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(glucose = glucose), logger = logger)
        advanceUntilIdle()
        val shown = viewModel.state.value.days
        assertTrue(shown.isNotEmpty())

        glucose.searchFailure = IllegalStateException("search read failed for $query")
        viewModel.onSearchQueryChanged(query)
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError, "the load-error banner is shown")
        assertEquals(query, failed.searchQuery)
        assertEquals(shown, failed.days)
        val record = logger.records.single()
        assertEquals(LogEventCode("ui.history_load_failed"), record.eventCode)
        assertFalse(record.toString().contains(query))

        glucose.searchFailure = null
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val recovered = viewModel.state.value
        assertFalse(recovered.loadError)
        assertEquals(query, recovered.searchQuery)
        assertEquals(listOf("shown"), recovered.days.flatMap { day -> day.rows.map { row -> row.id } })
    }

    @Test
    fun searchDosesFailureShowsBannerKeepsRowsAndLogsOnceWithoutQuery() = runHistoryTest {
        val query = "bolus"
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("shown", historyEpochMs(2026, 12, 14, 9, 10))))
        }
        val insulin = HistoryFakeInsulinRepository()
        val logger = FakeLogger()
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose, insulin = insulin),
            logger = logger,
        )
        advanceUntilIdle()
        val shown = viewModel.state.value.days
        assertTrue(shown.isNotEmpty())

        insulin.searchFailure = IllegalStateException("search read failed for $query")
        viewModel.onSearchQueryChanged(query)
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError, "the load-error banner is shown")
        assertEquals(query, failed.searchQuery)
        assertEquals(shown, failed.days)
        val record = logger.records.single()
        assertEquals(LogEventCode("ui.history_load_failed"), record.eventCode)
        assertFalse(record.toString().contains(query))
    }

    @Test
    fun searchFindsMealsByTextAndTypeWordAndHidesDeletedMeals() = runHistoryTest {
        val now = historyEpochMs(2026, 12, 14, 15, 0)
        val meal = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    historyMeal("borscht", historyEpochMs(2026, 12, 14, 13, 20), text = "Борщ с пастой"),
                    historyMeal("snack", historyEpochMs(2026, 12, 14, 11, 0), text = "Imported snack"),
                    historyMeal("deleted", historyEpochMs(2026, 12, 14, 10, 0), text = "Борщ удалённый"),
                ),
            )
            softDelete("deleted", historyEpochMs(2026, 12, 14, 10, 1))
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(meal = meal),
            clock = FakeClock(epochMs = now),
        )
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("борщ")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "borscht")

        viewModel.onSearchQueryChanged("meal")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "borscht", "snack")
    }

    @Test
    fun searchMealsFailureShowsBannerKeepsRowsAndLogsOnceWithoutQuery() = runHistoryTest {
        val query = "oats"
        val meal = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    historyMeal(
                        id = "shown",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 9, 10),
                        text = "shown meal",
                    ),
                ),
            )
        }
        val logger = FakeLogger()
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(meal = meal), logger = logger)
        advanceUntilIdle()
        val shown = viewModel.state.value.days
        assertTrue(shown.isNotEmpty())

        meal.failure = IllegalStateException("search read failed for $query")
        viewModel.onSearchQueryChanged(query)
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError, "the load-error banner is shown")
        assertEquals(query, failed.searchQuery)
        assertEquals(shown, failed.days)
        val record = logger.records.single()
        assertEquals(LogEventCode("ui.history_load_failed"), record.eventCode)
        assertFalse(record.toString().contains(query))
    }

    @Test
    fun searchFindsADoseByACyrillicCustomSiteName() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("custom-dose", historyEpochMs(2026, 12, 14, 13, 20)).copy(
                        injectionSite = InjectionSite("site-1"),
                    ),
                ),
            )
        }
        val sites = HistoryFakeSiteRepository().apply {
            sites.value = listOf(CustomInjectionSite("site-1", "Живот, зона липодистрофии"))
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(insulin = insulin, sites = sites))
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("липо")
        advanceUntilIdle()

        assertOnlyIds(viewModel, "custom-dose")
    }

    @Test
    fun searchFindsADoseAtAHiddenCustomSiteByName() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("custom-dose", historyEpochMs(2026, 12, 14, 13, 20)).copy(
                        injectionSite = InjectionSite("site-1"),
                    ),
                ),
            )
        }
        val sites = HistoryFakeSiteRepository().apply {
            sites.value = listOf(
                CustomInjectionSite("site-1", "Lipodystrophy zone", isHidden = true),
            )
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(insulin = insulin, sites = sites))
        advanceUntilIdle()

        viewModel.onSearchQueryChanged("lipo")
        advanceUntilIdle()

        assertOnlyIds(viewModel, "custom-dose")
    }

    @Test
    fun activeSearchReRunsWhenCustomSitesAreAddedOrRenamed() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("custom-dose", historyEpochMs(2026, 12, 14, 13, 20)).copy(
                        injectionSite = InjectionSite("site-1"),
                    ),
                ),
            )
        }
        val sites = HistoryFakeSiteRepository()
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(insulin = insulin, sites = sites))
        advanceUntilIdle()
        viewModel.onSearchQueryChanged("новая")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.days.isEmpty())

        sites.sites.value = listOf(CustomInjectionSite("site-1", "Новая зона"))
        advanceUntilIdle()
        assertOnlyIds(viewModel, "custom-dose")

        sites.sites.value = listOf(CustomInjectionSite("site-1", "Рубцовая зона"))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.days.isEmpty())

        viewModel.onSearchQueryChanged("рубц")
        advanceUntilIdle()
        assertOnlyIds(viewModel, "custom-dose")
    }

    private fun assertOnlyIds(viewModel: HistoryViewModel, vararg ids: String) {
        val actual = viewModel.state.value.days.flatMap { day -> day.rows.map { it.id } }
        assertEquals(ids.toList(), actual)
    }
}
