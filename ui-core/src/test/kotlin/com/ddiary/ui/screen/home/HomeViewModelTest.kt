package com.ddiary.ui.screen.home

import com.ddiary.common.Severity
import com.ddiary.diary.BasalReminderUseCase
import com.ddiary.diary.BasalSchedule
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.ObserveHomeUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ScheduledBasalDose
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.ui.component.TimelineRecordKind
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.ui.format.InsulinDoseFormatter
import com.ddiary.ui.screen.composer.FakeInsulinCatalogRepository
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.history.HistoryFakeMealRepository
import com.ddiary.ui.screen.history.historyMeal
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeGlucoseRepository
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.manualglucose.ManualGlucoseTime
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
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
        assertTrue(state.latestRecords.isEmpty())
        assertFalse(state.loadError)
        assertEquals(
            HomeTilesUi(
                insulinDoseText = null,
                insulinAge = null,
                insulinLast24hText = "0",
                insulinDosePluralCount = null,
                insulinLast24hPluralCount = 0,
            ),
            state.tiles,
        )
    }

    @Test
    fun aFreshReadingShowsItsValueUnitAgeAndLatestRecord() = runHomeTest {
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
        val row = state.latestRecords.single()
        assertEquals("a", row.id)
        assertEquals("124", row.valueText)
        assertEquals("mg/dL", row.unitText)
        val expectedTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
            .withLocale(Locale.ENGLISH)
            .format(LocalDateTime.of(2026, 12, 14, 14, 30))
        assertEquals(expectedTime, row.eventTimeText)
        assertFalse(row.isOutOfRange)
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
    fun showsOnlyTheThreeLatestManualRecordsNewestFirst() = runHomeTest {
        val base = epochMs(2026, 12, 14, 9, 0)
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                reading("old", base, 100.0),
                reading("newest", base + 3 * HOUR_MS, 150.0, GlucosePlausibilityStatus.OUT_OF_RANGE),
                reading("middle", base + 2 * HOUR_MS, 120.0),
                reading("second", base + HOUR_MS, 110.0),
                GlucoseReading(
                    id = "cgm",
                    value = GlucoseValue.fromMgDl(130.0),
                    status = GlucosePlausibilityStatus.OK,
                    eventTime = EventTime(base + 4 * HOUR_MS, utcOffsetSeconds = 7_200),
                    source = SourceId.CGM_DIRECT,
                    externalId = null,
                    updatedAtMs = 0L,
                ),
            ),
        )
        val viewModel = createViewModel(repository, FakeClock(base + 5 * HOUR_MS))
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals(listOf("newest", "middle", "second"), state.latestRecords.map { it.id })
        val latest = assertNotNull(state.latestReading)
        assertFalse(latest.isOutOfRange)
        assertEquals("130", latest.valueText)
        assertEquals(HomeHeaderSource.OTHER, latest.source)
        assertTrue(state.latestRecords.first().isOutOfRange)
        assertEquals("150", state.latestRecords.first().valueText)
    }

    @Test
    fun mixedLatestRecordsFormatGlucoseAndInsulinRows() = runHomeTest {
        val base = epochMs(2026, 12, 14, 12, 0)
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("glucose", base - 30 * MINUTE_MS, 124.0)))
        val insulin = FakeInsulinRepository().apply {
            emitDoses(listOf(insulinRecord("bolus", base - 10 * MINUTE_MS, doseUnits = 4.5)))
        }
        val viewModel = createViewModel(repository, FakeClock(base), insulin)
        advanceUntilIdle()

        val rows = viewModel.state.value.latestRecords
        assertEquals(listOf("bolus", "glucose"), rows.map { it.id })
        val insulinRow = rows.first()
        assertEquals(TimelineRecordKind.INSULIN_BOLUS, insulinRow.kind)
        assertEquals("4.5", insulinRow.valueText)
        assertEquals("U", insulinRow.unitText)
        assertEquals(
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
                .withLocale(Locale.ENGLISH)
                .format(LocalDateTime.of(2026, 12, 14, 13, 50)),
            insulinRow.eventTimeText,
        )
        assertEquals(TimelineRecordKind.GLUCOSE, rows.last().kind)
    }

    @Test
    fun mealRowsShowCarbsOrCarbsNotSetWithMealTextAndCompanionAndAreReadOnly() = runHomeTest {
        val base = epochMs(2026, 12, 14, 12, 0)
        val meal = HistoryFakeMealRepository().apply {
            emitMeals(
                listOf(
                    historyMeal("with-carbs", base - 20 * MINUTE_MS, text = "beet soup", carbsGrams = 41.0),
                    historyMeal("no-carbs", base - 10 * MINUTE_MS, text = "mystery dish", carbsGrams = null),
                ),
            )
        }
        val viewModel = createViewModel(
            FakeGlucoseRepository(),
            FakeClock(base),
            extra = HomeTestExtra(mealRepository = meal),
        )
        advanceUntilIdle()

        val rows = viewModel.state.value.latestRecords
        assertEquals(listOf("no-carbs", "with-carbs"), rows.map { it.id })
        val noCarbsRow = rows.first()
        assertEquals(TimelineRecordKind.MEAL, noCarbsRow.kind)
        assertEquals("Carbs not set", noCarbsRow.valueText)
        assertNull(noCarbsRow.unitText)
        assertEquals("mystery dish · Companion", noCarbsRow.subtitleText)
        assertFalse(noCarbsRow.editable)
        val carbsRow = rows.last()
        assertEquals("41 g carbs", carbsRow.valueText)
        assertEquals("beet soup · Companion", carbsRow.subtitleText)
    }

    @Test
    fun basalInsulinRowsUseTheBasalKind() = runHomeTest {
        val base = epochMs(2026, 12, 14, 12, 0)
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    insulinRecord("basal", base - 20 * MINUTE_MS, doseUnits = 12.0, category = InsulinCategory.BASAL),
                    insulinRecord("bolus", base - 10 * MINUTE_MS, doseUnits = 4.0),
                ),
            )
        }
        val viewModel = createViewModel(FakeGlucoseRepository(), FakeClock(base), insulin)
        advanceUntilIdle()

        val rows = viewModel.state.value.latestRecords
        assertEquals(listOf("bolus", "basal"), rows.map { it.id })
        assertEquals(TimelineRecordKind.INSULIN_BOLUS, rows.first().kind)
        assertEquals(TimelineRecordKind.INSULIN_BASAL, rows.last().kind)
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
        assertEquals(listOf("saved", "older"), state.latestRecords.map { it.id })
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
        assertEquals("Tresiba · 13.75 U as scheduled · in 25 min", reminder.lineText)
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
        assertEquals("Tresiba · 14 U as scheduled · 10 min ago", reminder.lineText)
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
            "Tresiba · 14 U as scheduled · in 25 min",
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
            "Tresiba · 14 U as scheduled · in 25 min",
            assertNotNull(viewModel.state.value.basalReminder).lineText,
        )

        clock.epochMs += MINUTE_MS
        viewModel.onMinuteTick()
        advanceUntilIdle()

        assertEquals(
            "Tresiba · 14 U as scheduled · in 24 min",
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
        val catalogRepository: FakeInsulinCatalogRepository = FakeInsulinCatalogRepository(homeCatalogEntries()),
        val logger: FakeLogger = FakeLogger(),
        val idGenerator: FakeIdGenerator = FakeIdGenerator(),
        val mealRepository: HistoryFakeMealRepository = HistoryFakeMealRepository(),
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
