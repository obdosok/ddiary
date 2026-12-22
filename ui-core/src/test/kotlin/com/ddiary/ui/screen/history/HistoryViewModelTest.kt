package com.ddiary.ui.screen.history

import com.ddiary.common.LogEventCode
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.insulin.InjectionSide
import com.ddiary.domain.insulin.InjectionSite
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeLogger
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @Test
    fun startsLoadingThenShowsTheEmptyState() = runHistoryTest {
        val viewModel = createHistoryViewModel()
        assertTrue(viewModel.state.value.isLoading)

        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertTrue(state.days.isEmpty())
        assertFalse(state.hasMore)
        assertFalse(state.isLoadingEarlier)
        assertFalse(state.loadError)
    }

    @Test
    fun mapsDayHeadersAndInsulinRowContent() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("glucose-12-dec", historyEpochMs(2026, 12, 12, 8, 0), mgDl = 100.0)))
        }
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin(
                        id = "bolus",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 13, 20),
                    ).copy(
                        isAirShot = true,
                        source = SourceId.NFC_PEN,
                        injectionSite = InjectionSite.ABDOMEN,
                        injectionSide = InjectionSide.LEFT,
                    ),
                    historyInsulin(
                        id = "basal",
                        utcEpochMs = historyEpochMs(2026, 12, 13, 20, 0),
                        doseUnits = 14.0,
                        insulinId = "lantus",
                        category = InsulinCategory.BASAL,
                    ),
                ),
            )
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose, insulin = insulin),
        )
        viewModel.onShowAirShotsChanged(true)
        advanceUntilIdle()

        val days = viewModel.state.value.days
        assertEquals(
            listOf(
                HistoryDayTitle.Today,
                HistoryDayTitle.Yesterday,
                HistoryDayTitle.Date("12 December"),
            ),
            days.map { it.title },
        )
        assertBolusRow(days[0].rows.first())
        assertBasalRow(days[1].rows.single())
    }

    private fun assertBolusRow(row: HistoryRowUi) {
        assertEquals("bolus", row.id)
        assertEquals(TimelineRecordKind.INSULIN_BOLUS, row.kind)
        assertEquals("4 U bolus", row.title)
        assertEquals("Fiasp · Abdomen, left · NFC pen · air shot", row.subtitle)
        val expectedTime = InsulinDoseFormatter(Locale.ENGLISH).formatTime(
            EventTime(utcEpochMs = historyEpochMs(2026, 12, 14, 13, 20), utcOffsetSeconds = 0),
        )
        assertEquals(expectedTime, row.eventTimeText)
        assertFalse(row.isOutOfRange)
    }

    private fun assertBasalRow(row: HistoryRowUi) {
        assertEquals("14 U basal", row.title)
        assertEquals("Lantus · site not set", row.subtitle)
        assertEquals(TimelineRecordKind.INSULIN_BASAL, row.kind)
    }

    @Test
    fun mapsGlucoseRowContentAndOutOfRangeMarker() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(
                listOf(
                    historyGlucose(
                        id = "glucose-today",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 9, 10),
                        status = GlucosePlausibilityStatus.OUT_OF_RANGE,
                    ),
                    historyGlucose("glucose-12-dec", historyEpochMs(2026, 12, 12, 8, 0), mgDl = 100.0),
                ),
            )
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(glucose = glucose))
        advanceUntilIdle()

        val days = viewModel.state.value.days
        val glucoseRow = days[0].rows.single()
        assertEquals(TimelineRecordKind.GLUCOSE, glucoseRow.kind)
        assertEquals("124\u00A0mg/dL", glucoseRow.title)
        assertEquals("Fingerstick", glucoseRow.subtitle)
        assertTrue(glucoseRow.isOutOfRange)
        assertEquals("100\u00A0mg/dL", days[1].rows.single().title)
    }

    @Test
    fun usesTheCurrentDisplayUnitForGlucoseRows() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("g", historyEpochMs(2026, 12, 14, 9, 10), mgDl = 124.0)))
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose),
            render = HistoryRenderOptions(displayUnit = DisplayUnit.MMOL_L),
        )
        advanceUntilIdle()

        assertEquals("6.9\u00A0mmol/L", viewModel.state.value.days.single().rows.single().title)
    }

    @Test
    fun labelsCompanionSourceAndSiteSide() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin(
                        id = "companion",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 13, 20),
                    ).copy(
                        source = SourceId.LOCAL_COMPANION,
                        injectionSite = InjectionSite.ARM,
                        injectionSide = InjectionSide.RIGHT,
                    ),
                ),
            )
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(insulin = insulin))
        advanceUntilIdle()

        assertEquals(
            "Fiasp · Arm, right · Companion",
            viewModel.state.value.days.single().rows.single().subtitle,
        )
    }

    @Test
    fun mapsImportedMealRowWithCarbsMealTextCompanionAndOpensTheReadOnlyView() = runHistoryTest {
        val meal = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    historyMeal(
                        id = "meal",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 12, 30),
                        text = "beet soup",
                        carbsGrams = 41.0,
                    ),
                ),
            )
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(meal = meal))
        advanceUntilIdle()

        val row = viewModel.state.value.days.single().rows.single()
        assertEquals("meal", row.id)
        assertEquals(TimelineRecordKind.MEAL, row.kind)
        assertEquals("41 g carbs", row.title)
        assertEquals("beet soup · Companion", row.subtitle)
        assertTrue(row.editable)
    }

    @Test
    fun mapsImportedMealWithoutCarbsAsCarbsNotSetNeverZero() = runHistoryTest {
        val meal = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    historyMeal(
                        id = "meal",
                        utcEpochMs = historyEpochMs(2026, 12, 14, 12, 30),
                        text = "mystery dish",
                        carbsGrams = null,
                    ),
                ),
            )
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(meal = meal))
        advanceUntilIdle()

        val row = viewModel.state.value.days.single().rows.single()
        assertEquals("Carbs not set", row.title)
        assertEquals("mystery dish · Companion", row.subtitle)
    }

    @Test
    fun labelsAHiddenCustomSiteWithItsNameNotItsId() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    historyInsulin("custom-site", historyEpochMs(2026, 12, 14, 13, 20)).copy(
                        injectionSite = InjectionSite("site-1"),
                    ),
                ),
            )
        }
        val sites = HistoryFakeSiteRepository().apply {
            sites.value = listOf(com.ddiary.diary.CustomInjectionSite("site-1", "Old zone", isHidden = true))
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(insulin = insulin, sites = sites))
        advanceUntilIdle()

        assertEquals(
            "Fiasp · Old zone",
            viewModel.state.value.days.single().rows.single().subtitle,
        )
    }

    @Test
    fun usesTheSubtitleSeparatorFromDisplayCopy() = runHistoryTest {
        val insulin = HistoryFakeInsulinRepository().apply {
            emitDoses(listOf(historyInsulin("dose", historyEpochMs(2026, 12, 14, 13, 20))))
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(insulin = insulin),
            render = HistoryRenderOptions(subtitleSeparator = " / "),
        )
        advanceUntilIdle()

        assertEquals(
            "Fiasp / site not set",
            viewModel.state.value.days.single().rows.single().subtitle,
        )
    }

    @Test
    fun localizesTheDateHeaderWithTheLocale() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("g", historyEpochMs(2026, 12, 12, 8, 0))))
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose),
            render = HistoryRenderOptions(locale = Locale.forLanguageTag("ru")),
        )
        advanceUntilIdle()

        assertEquals(
            HistoryDayTitle.Date("12 декабря"),
            viewModel.state.value.days.single().title,
        )
    }

    @Test
    fun loadsEarlierSevenDayPagesUntilHasMoreIsFalse() = runHistoryTest {
        val now = historyEpochMs(2026, 12, 14, 12, 0)
        val dayMs = 24 * 60 * 60 * 1_000L
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(
                listOf(
                    historyGlucose("page1", now - dayMs),
                    historyGlucose("page2", now - 8 * dayMs),
                    historyGlucose("page3", now - 15 * dayMs),
                ),
            )
        }
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose),
            clock = FakeClock(epochMs = now),
        )
        advanceUntilIdle()
        assertOnlyIds(viewModel, "page1")
        assertTrue(viewModel.state.value.hasMore)

        viewModel.onLoadEarlier()
        assertTrue(viewModel.state.value.isLoadingEarlier)
        advanceUntilIdle()
        assertOnlyIds(viewModel, "page1", "page2")
        assertTrue(viewModel.state.value.hasMore)
        assertFalse(viewModel.state.value.isLoadingEarlier)

        viewModel.onLoadEarlier()
        advanceUntilIdle()
        assertOnlyIds(viewModel, "page1", "page2", "page3")
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun loadErrorKeepsShownContentAndRetryRecovers() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            emit(listOf(historyGlucose("shown", historyEpochMs(2026, 12, 14, 9, 10))))
        }
        val logger = FakeLogger()
        val viewModel = createHistoryViewModel(
            fakes = HistoryFakes(glucose = glucose),
            logger = logger,
        )
        advanceUntilIdle()
        val shown = viewModel.state.value.days

        glucose.failure = IllegalStateException("disk failure with health data")
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val failed = viewModel.state.value
        assertTrue(failed.loadError)
        assertFalse(failed.isLoading)
        assertEquals(shown, failed.days)
        val record = logger.records.single()
        assertEquals(LogEventCode("ui.history_load_failed"), record.eventCode)
        assertTrue(record.error?.stackTrace?.contains("health data") == false)

        glucose.failure = null
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val recovered = viewModel.state.value
        assertFalse(recovered.loadError)
        assertEquals(shown, recovered.days)
    }

    @Test
    fun initialFailureShowsTheErrorWithoutTheEmptyState() = runHistoryTest {
        val glucose = HistoryFakeGlucoseRepository().apply {
            failure = IllegalStateException("unavailable")
        }
        val viewModel = createHistoryViewModel(fakes = HistoryFakes(glucose = glucose))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.loadError)
        assertFalse(state.isLoading)
        assertTrue(state.days.isEmpty())
    }

    private fun assertOnlyIds(viewModel: HistoryViewModel, vararg ids: String) {
        val actual = viewModel.state.value.days.flatMap { day ->
            day.rows.map { row -> row.id }
        }
        assertEquals(ids.toList(), actual)
    }
}
