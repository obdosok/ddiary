package com.ddiary.ui.screen.home

import com.ddiary.ui.screen.composer.storedMeal
import com.ddiary.common.Severity
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.composer.FakeInsulinCatalogRepository
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.history.HistoryFakeMealRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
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
class HomeViewModelTest {
    @Test
    fun noReadingShowsTheEmptyStateAfterTheFirstEmission() = runHomeTest {
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(epochMs(2026, 12, 14, 12, 30)))
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.latestReading)
        assertFalse(state.loadError)
        assertEquals(
            HomeTilesUi(
                insulinDoseText = null,
                insulinAge = null,
                insulinLast24hText = "0",
                insulinDosePluralCount = null,
                insulinLast24hPluralCount = 0,
                carbsLast24hText = "0",
            ),
            state.tiles,
        )
    }

    @Test
    fun aFreshReadingShowsItsValueUnitAndAge() = runHomeTest {
        val clock = FakeClock(epochMs(2026, 12, 14, 12, 30))
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("a", epochMs(2026, 12, 14, 12, 30), 124.0)))
        val viewModel = createViewModel(repository, clock)
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertFalse(state.loadError)
        val latest = assertNotNull(state.latestReading)
        assertEquals("124", latest.valueText)
        assertEquals("mg/dL", latest.unitText)
        assertEquals(HomeAge.Minutes(0), latest.age)
        assertFalse(latest.isOutOfRange)
    }

    @Test
    fun insulinTileShowsLastDoseAgeAndTheLast24HourTotal() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val clock = FakeClock(now)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    insulinRecord("last", now - 22 * MINUTE_MS, doseUnits = 4.0),
                    insulinRecord("older", now - 2 * HOUR_MS, doseUnits = 14.0),
                    insulinRecord("too-old", now - 25 * HOUR_MS, doseUnits = 9.0),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), clock, insulin)
        advanceUntilIdle()

        val tiles = viewModel.state.value.tiles
        assertEquals("4", tiles.insulinDoseText)
        assertEquals(HomeAge.Minutes(22), tiles.insulinAge)
        assertEquals("18", tiles.insulinLast24hText)
        assertEquals(4, tiles.insulinDosePluralCount)
        assertEquals(18, tiles.insulinLast24hPluralCount)
    }

    @Test
    fun mealTileShowsCarbsWithThePortionFactorAndItsAge() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val meals = HistoryFakeMealRepository().apply {
            emitMeals(listOf(mealReading("meal", now - 70 * MINUTE_MS, portionFactor = 1.5)))
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), extra = HomeTestExtra(meals))
        advanceUntilIdle()

        val meal = assertNotNull(viewModel.state.value.tiles.meal)
        assertEquals("meal", meal.id)
        assertEquals("45", meal.carbsText)
        assertEquals(HomeAge.HoursMinutes(1, 10), meal.age)
    }

    @Test
    fun last24hTileSumsTheCarbsOfMealsInsideTheWindowOnly() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val meals = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    mealReading("recent", now - 70 * MINUTE_MS, portionFactor = 1.5),
                    mealReading("earlier", now - 3 * HOUR_MS, portionFactor = 1.0),
                    mealReading("too-old", now - 25 * HOUR_MS, portionFactor = 1.0),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), extra = HomeTestExtra(meals))
        advanceUntilIdle()

        assertEquals("75", viewModel.state.value.tiles.carbsLast24hText)
    }

    @Test
    fun insulinTileKeepsTheLastBolusWhenABasalDoseIsNewer() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    insulinRecord("bolus", now - 4 * HOUR_MS, doseUnits = 7.0),
                    insulinRecord("basal", now - HOUR_MS, doseUnits = 22.0, category = InsulinCategory.BASAL),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), insulin)
        advanceUntilIdle()

        val tiles = viewModel.state.value.tiles
        assertEquals("7", tiles.insulinDoseText)
        assertEquals(HomeAge.Hours(4), tiles.insulinAge)
    }

    @Test
    fun importedMealWithoutCarbsKeepsNullCarbsTextForTheCarbsNotSetCopy() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val meals = HistoryFakeMealRepository().apply {
            emitMeals(listOf(importedMealWithoutCarbs("imported", now - 5 * MINUTE_MS)))
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), extra = HomeTestExtra(meals))
        advanceUntilIdle()

        val meal = assertNotNull(viewModel.state.value.tiles.meal)
        assertEquals("imported", meal.id)
        assertNull(meal.carbsText)
        assertEquals(HomeAge.Minutes(5), meal.age)
    }

    @Test
    fun manualTitleOnlyMealKeepsNullCarbsTextForTheCarbsNotSetCopy() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val titleOnly = storedMeal(
            text = "beet soup",
            components = emptyList(),
            time = EventTime(now - 5 * MINUTE_MS, 0),
        )
        val meals = HistoryFakeMealRepository().apply { emitMeals(listOf(titleOnly)) }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), extra = HomeTestExtra(meals))
        advanceUntilIdle()

        val meal = assertNotNull(viewModel.state.value.tiles.meal)
        assertNull(meal.carbsText)
    }

    @Test
    fun noActiveMealLeavesTheMealTileEmpty() = runHomeTest {
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(epochMs(2026, 12, 14, 12, 30)))
        advanceUntilIdle()

        assertNull(viewModel.state.value.tiles.meal)
    }

    @Test
    fun mealAgeMovesWithTheClock() = runHomeTest {
        val mealTime = epochMs(2026, 12, 14, 12, 0)
        val clock = FakeClock(mealTime + 25 * MINUTE_MS)
        val meals = HistoryFakeMealRepository().apply {
            emitMeals(listOf(mealReading("meal", mealTime, portionFactor = 1.0)))
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), clock, extra = HomeTestExtra(meals))
        advanceUntilIdle()
        assertEquals(HomeAge.Minutes(25), assertNotNull(viewModel.state.value.tiles.meal).age)

        clock.epochMs = mealTime + 2 * HOUR_MS + 5 * MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()
        assertEquals(HomeAge.HoursMinutes(2, 5), assertNotNull(viewModel.state.value.tiles.meal).age)
    }

    @Test
    fun insulinTotalDoesNotDriftInDisplayedDecimal() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    insulinRecord("a", now - 3 * HOUR_MS, doseUnits = 0.1),
                    insulinRecord("b", now - 2 * HOUR_MS, doseUnits = 0.2),
                    insulinRecord("c", now - HOUR_MS, doseUnits = 1.1),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), insulin)
        advanceUntilIdle()

        assertEquals("1.4", viewModel.state.value.tiles.insulinLast24hText)
        assertEquals(2, viewModel.state.value.tiles.insulinLast24hPluralCount)
    }

    @Test
    fun ageTextMovesWithTheClockAndSplitsHoursAndMinutes() = runHomeTest {
        val readingTime = epochMs(2026, 12, 14, 12, 0)
        val clock = FakeClock(readingTime + 25 * MINUTE_MS)
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("a", readingTime, 124.0)))
        val viewModel = createViewModel(repository, clock)
        advanceUntilIdle()
        assertEquals(HomeAge.Minutes(25), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs += MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()
        assertEquals(HomeAge.Minutes(26), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readingTime + 2 * HOUR_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()
        assertEquals(HomeAge.Hours(2), assertNotNull(viewModel.state.value.latestReading).age)

        clock.epochMs = readingTime + 2 * HOUR_MS + 5 * MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()
        assertEquals(HomeAge.HoursMinutes(2, 5), assertNotNull(viewModel.state.value.latestReading).age)
    }

    @Test
    fun minuteTickSlidesThe24HourWindow() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 0)
        val clock = FakeClock(now)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(listOf(insulinRecord("edge", now - 24 * HOUR_MS, doseUnits = 4.0)))
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), clock, insulin)
        advanceUntilIdle()
        assertEquals("4", viewModel.state.value.tiles.insulinLast24hText)

        clock.epochMs += MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()

        assertEquals("4", viewModel.state.value.tiles.insulinDoseText)
        assertEquals("0", viewModel.state.value.tiles.insulinLast24hText)
        assertEquals(0, viewModel.state.value.tiles.insulinLast24hPluralCount)
    }

    @Test
    fun stateReEmitsWhenANewDoseIsSaved() = runHomeTest {
        val now = epochMs(2026, 12, 14, 12, 30)
        val older = insulinRecord("older", now - 2 * HOUR_MS, doseUnits = 4.0)
        val insulin = FakeInsulinRepository().apply { emitDoses(listOf(older)) }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(now), insulin)
        advanceUntilIdle()
        assertEquals("4", viewModel.state.value.tiles.insulinLast24hText)

        val saved = insulinRecord("saved", now - 5 * MINUTE_MS, doseUnits = 6.0)
        insulin.emitDoses(listOf(older, saved))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("6", state.tiles.insulinDoseText)
        assertEquals(HomeAge.Minutes(5), state.tiles.insulinAge)
        assertEquals("10", state.tiles.insulinLast24hText)
    }

    @Test
    fun aLoadFailureIsLoggedPerAttemptWithItsOwnTraceIdAndRetryRecovers() = runHomeTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("disk broken 124 mg/dL")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(
            repository,
            FakeClock(epochMs(2026, 12, 14, 12, 30)),
            extra = HomeTestExtra(logger = logger, idGenerator = idGenerator),
        )
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.loadError)
        val first = logger.records.single()
        assertEquals("ui.home_load_failed", first.eventCode.value)
        assertEquals(Severity.ERROR, first.severity)
        assertEquals(idGenerator.issued[0], first.traceId.value)
        val error = assertNotNull(first.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("disk broken"))

        repository.observationFailure = null
        repository.emit(listOf(reading("a", epochMs(2026, 12, 14, 12, 30), 124.0)))
        viewModel.onRetryLoad()
        advanceUntilIdle()
        val retried = viewModel.state.value
        assertFalse(retried.loadError)
        assertNotNull(retried.latestReading)
        assertEquals(1, logger.records.size)
        assertNotEquals(idGenerator.issued[0], idGenerator.issued[1])
    }

    @Test
    fun aRetryFailureLogsANewTraceId() = runHomeTest {
        val repository = FakeGlucoseRepository()
        repository.observationFailure = IllegalStateException("read failed")
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(
            repository,
            FakeClock(epochMs(2026, 12, 14, 12, 30)),
            extra = HomeTestExtra(logger = logger, idGenerator = idGenerator),
        )
        advanceUntilIdle()
        viewModel.onRetryLoad()
        advanceUntilIdle()
        assertEquals(2, logger.records.size)
        assertEquals(idGenerator.issued[0], logger.records[0].traceId.value)
        assertEquals(idGenerator.issued[1], logger.records[1].traceId.value)
        assertNotEquals(logger.records[0].traceId, logger.records[1].traceId)
        assertTrue(viewModel.state.value.loadError)
    }

    @Test
    fun noBasalScheduleShowsNoBasalCard() = runHomeTest {
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            FakeClock(epochMs(2026, 12, 14, 15, 0)),
        )
        advanceUntilIdle()
        assertNull(viewModel.state.value.basalReminder)
    }

    @Test
    fun dueBasalScheduleShowsTheCardWithDueInTextAndUnroundedDose() = runHomeTest {
        val schedule = FakeBasalScheduleRepository(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(13.75)))),
        )
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 35))
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            clock,
            scheduleRepository = schedule,
        )
        advanceUntilIdle()

        val reminder = assertNotNull(viewModel.state.value.basalReminder)
        val time = InsulinDoseFormatter(Locale.ENGLISH).formatTime(EventTime(epochMs(2026, 12, 14, 15, 0), 0))
        assertEquals("Basal at $time", reminder.titleText)
        assertEquals("Tresiba · 13.75 U · in 25 min", reminder.lineText)
        assertEquals("tresiba", reminder.insulinId)
        assertEquals(13.75, reminder.standardDose.units)
        assertEquals("Tresiba", reminder.insulinName)
        assertEquals("13.75", reminder.doseText)
        assertEquals(2, reminder.dosePluralCount)
        assertEquals(HomeAge.Minutes(25), reminder.age)
        assertFalse(reminder.isOverdue)
    }

    @Test
    fun afterTheScheduledTimeTheCardUsesTheOverdueText() = runHomeTest {
        val schedule = FakeBasalScheduleRepository(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0)))),
        )
        val clock = FakeClock(epochMs(2026, 12, 14, 15, 10))
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            clock,
            scheduleRepository = schedule,
        )
        advanceUntilIdle()

        val reminder = assertNotNull(viewModel.state.value.basalReminder)
        assertEquals("Tresiba · 14 U · 10 min ago", reminder.lineText)
        assertEquals(HomeAge.Minutes(10), reminder.age)
        assertTrue(reminder.isOverdue)
    }

    @Test
    fun hiddenInsulinKeepsItsCatalogNameOnTheCard() = runHomeTest {
        val catalog = FakeInsulinCatalogRepository(
            homeCatalogEntries().map { if (it.id == "tresiba") it.copy(isHidden = true) else it },
        )
        val schedule = FakeBasalScheduleRepository(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0)))),
        )
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            FakeClock(epochMs(2026, 12, 14, 14, 35)),
            scheduleRepository = schedule,
            extra = HomeTestExtra(catalogRepository = catalog),
        )
        advanceUntilIdle()

        assertEquals(
            "Tresiba · 14 U · in 25 min",
            assertNotNull(viewModel.state.value.basalReminder).lineText,
        )
    }

    @Test
    fun minuteTickUpdatesTheBasalCardAge() = runHomeTest {
        val schedule = FakeBasalScheduleRepository(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0)))),
        )
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 35))
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            clock,
            scheduleRepository = schedule,
        )
        advanceUntilIdle()
        assertEquals(
            "Tresiba · 14 U · in 25 min",
            assertNotNull(viewModel.state.value.basalReminder).lineText,
        )

        clock.epochMs += MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()

        assertEquals(
            "Tresiba · 14 U · in 24 min",
            assertNotNull(viewModel.state.value.basalReminder).lineText,
        )
    }

    @Test
    fun loggingABasalDoseClearsTheCard() = runHomeTest {
        val schedule = FakeBasalScheduleRepository(
            BasalSchedule("tresiba", listOf(ScheduledBasalDose(15 * 60, InsulinUnits(14.0)))),
        )
        val clock = FakeClock(epochMs(2026, 12, 14, 14, 50))
        val insulin = FakeInsulinRepository()
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            clock,
            insulinRepository = insulin,
            scheduleRepository = schedule,
        )
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.basalReminder)

        insulin.emitDoses(
            listOf(
                insulinRecord(
                    "basal",
                    epochMs(2026, 12, 14, 14, 55),
                    doseUnits = 14.0,
                    category = InsulinCategory.BASAL,
                ),
            ),
        )
        advanceUntilIdle()

        assertNull(viewModel.state.value.basalReminder)
    }

    private data class HomeTestExtra(
        val mealRepository: HistoryFakeMealRepository = HistoryFakeMealRepository(),
        val catalogRepository: FakeInsulinCatalogRepository = FakeInsulinCatalogRepository(homeCatalogEntries()),
        val logger: FakeLogger = FakeLogger(),
        val idGenerator: FakeIdGenerator = FakeIdGenerator(),
    )

    private fun mealReading(id: String, utcEpochMs: Long, portionFactor: Double): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = "oats",
            components = listOf(
                MealComponent(
                    name = "Oats",
                    naturalUnit = NaturalUnit.G,
                    unitCount = 30.0,
                    macrosPerUnit = Macronutrients(carbsGrams = 1.0, proteinGrams = 0.0, fatGrams = 0.0),
                ),
            ),
            source = SourceId.MANUAL,
            portionFactor = portionFactor,
        ),
        eventTime = EventTime(utcEpochMs, 0),
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun importedMealWithoutCarbs(id: String, utcEpochMs: Long): MealReading = MealReading(
        id = id,
        meal = MealRecord(text = "", components = emptyList(), source = SourceId.LOCAL_COMPANION),
        eventTime = EventTime(utcEpochMs, 0),
        externalId = "ext-$id",
        updatedAtMs = utcEpochMs,
        sourceRevision = 1L,
    )

    private fun createViewModel(
        repository: FakeGlucoseRepository,
        clock: FakeClock,
        insulinRepository: FakeInsulinRepository = FakeInsulinRepository(),
        scheduleRepository: FakeBasalScheduleRepository = FakeBasalScheduleRepository(),
        extra: HomeTestExtra = HomeTestExtra(),
    ): HomeViewModel = HomeViewModel(
        dependencies = HomeDependencies(
            observeHome = ObserveHomeUseCase(repository, insulinRepository, extra.mealRepository, clock),
            basalReminder = BasalReminderUseCase(scheduleRepository, insulinRepository, clock, FixedOffsetResolver),
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(extra.catalogRepository),
            idGenerator = extra.idGenerator,
            logger = extra.logger,
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        ),
        time = ManualGlucoseTime(clock, DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC)),
        display = homeDisplay(),
    )

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 7_200),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun insulinRecord(
        id: String,
        utcEpochMs: Long,
        doseUnits: Double,
        category: InsulinCategory = InsulinCategory.BOLUS,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = category,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 7_200),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runHomeTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
