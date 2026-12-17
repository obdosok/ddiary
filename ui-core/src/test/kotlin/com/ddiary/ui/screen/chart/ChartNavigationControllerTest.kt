package com.ddiary.ui.screen.chart

import com.ddiary.common.Severity
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.diary.ObserveChartWindowUseCase
import com.ddiary.diary.ObserveDisplayUnitUseCase
import com.ddiary.diary.ObserveGlucoseReadingsUseCase
import com.ddiary.domain.DomainError
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartEvent
import com.ddiary.ui.chart.ChartLoadedRange
import com.ddiary.ui.chart.ChartNavigationState
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ChartNavigationControllerTest {
    @Test
    fun jumpToADayOlderThanTheLoadedRangeLoadsThatDayAndSetsItsThreeDayRange() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val date = LocalDate.of(2026, 12, 10)
        val reading = reading("old", epochMs(2026, 12, 10, 12, 0), 124.0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFlow = { flow { emit(listOf(reading)) } }
        }
        val state = initialNowState(now)
        val controller = createController(repository, FakeClock(now), state)

        controller.jumpToDay(date)
        runCurrent()

        val current = state.value
        assertEquals(chartDayViewport(date), current.viewport)
        assertEquals(chartDayLoadedRange(date), current.navigation.loadedRange)
        assertEquals(listOf(ChartPoint.from(reading)), current.points)
        assertFalse(current.followingNow)
        assertFalse(current.isLoading)
        assertFalse(current.loadError)
        assertTrue(current.navigation.customRange)
    }

    @Test
    fun aDayLoadedByJumpCarriesItsDosesAndMealsAsMarkers() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val date = LocalDate.of(2026, 12, 10)
        val reading = reading("old", epochMs(2026, 12, 10, 12, 0), 124.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(reading)) }
        val bolus = insulinRecord("bolus", epochMs(2026, 12, 10, 8, 0), 4.0)
        val airShot = insulinRecord("air-shot", epochMs(2026, 12, 10, 8, 30), 0.5).copy(isAirShot = true)
        val insulin = FakeInsulinRepository().apply { emitDoses(listOf(bolus, airShot)) }
        val meal = mealReading("meal", epochMs(2026, 12, 10, 9, 0), "Breakfast", 40.0)
        val meals = ChartFakeMealRepository().apply { emit(listOf(meal)) }
        val state = initialNowState(now)
        val controller = createController(
            repository,
            FakeClock(now),
            state,
            ControllerTestDeps(insulin = insulin, meals = meals),
        )

        controller.jumpToDay(date)
        runCurrent()

        assertEquals(listOf(ChartEvent.from(bolus), ChartEvent.from(meal)), state.value.events)
        assertEquals(listOf(ChartPoint.from(reading)), state.value.points)
    }

    @Test
    fun jumpToAnOlderDayShowsTheWholeLocalDayAndStopsFollowing() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val date = LocalDate.of(2026, 12, 13)
        val repository = ChartFakeGlucoseRepository()
        val state = initialNowState(now).also {
            it.value = it.value.copy(isLoading = false, followingNow = true)
        }
        val controller = createController(repository, FakeClock(now), state)

        controller.jumpToDay(date)

        val current = state.value
        assertEquals(chartDayViewport(date), current.viewport)
        assertEquals(ChartSpan.TWENTY_FOUR_HOURS, current.span)
        assertFalse(current.followingNow)
        assertEquals(ChartEmptyState.NO_READINGS_IN_WINDOW, current.emptyState)
        assertEquals(chartDefaultLoadedRange(now), current.navigation.loadedRange)
        assertFalse(current.navigation.customRange)
    }

    @Test
    fun futureDaysAreRejectedWithoutChangingTheWindow() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository()
        val state = initialNowState(now)
        val before = state.value
        val controller = createController(repository, FakeClock(now), state)

        controller.jumpToDay(LocalDate.of(2026, 12, 16))

        assertEquals(before, state.value)
    }

    @Test
    fun focusOlderThanThreeDaysLoadsItsDayCentresTheWindowAndStopsFollowing() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val focusTime = epochMs(2026, 12, 10, 12, 0)
        val reading = reading("old", focusTime, 120.0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFlow = { flow { emit(listOf(reading)) } }
        }
        val state = initialNowState(now)
        val controller = createController(repository, FakeClock(now), state)

        controller.focusOn(focusTime, utcOffsetSeconds = 0)
        runCurrent()

        val current = state.value
        val date = LocalDate.of(2026, 12, 10)
        assertEquals(ChartViewport.centredOn(focusTime, ChartSpan.SIX_HOURS.millis), current.viewport)
        assertEquals(chartDayLoadedRange(date), current.navigation.loadedRange)
        assertEquals(listOf(ChartPoint.from(reading)), current.points)
        assertFalse(current.followingNow)
        assertFalse(current.loadError)
        assertTrue(current.navigation.customRange)
    }

    @Test
    fun focusUsesTheRecordsStoredOffsetToPickItsLocalDay() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val focusTime = epochMs(2026, 12, 10, 23, 30)
        val reading = reading("late", focusTime, 120.0)
            .copy(eventTime = EventTime(focusTime, utcOffsetSeconds = 7_200))
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(reading)) }
        val state = initialNowState(now)
        val controller = createController(repository, FakeClock(now), state)

        controller.handle(ChartNavigationAction.FocusTime(focusTime, utcOffsetSeconds = 7_200))
        runCurrent()

        val date = LocalDate.of(2026, 12, 11)
        val current = state.value
        assertEquals(chartDayLoadedRange(date), current.navigation.loadedRange)
        assertEquals(ChartViewport.centredOn(focusTime, ChartSpan.SIX_HOURS.millis), current.viewport)
        assertEquals(listOf(ChartPoint.from(reading)), current.points)
    }

    @Test
    fun focusWithinTheLoadedRangeStopsFollowingWithoutLoadingADay() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val focusTime = now - 4 * HOUR_MS
        var windowSubscriptions = 0
        val repository = ChartFakeGlucoseRepository().apply {
            windowFlow = { _ -> windowSubscriptions += 1; flow { emit(emptyList()) } }
        }
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(repository, FakeClock(now), state)

        controller.focusOn(focusTime, utcOffsetSeconds = 0)

        assertEquals(0, windowSubscriptions)
        val current = state.value
        assertEquals(ChartViewport.centredOn(focusTime, ChartSpan.SIX_HOURS.millis), current.viewport)
        assertFalse(current.followingNow)
        assertEquals(chartDefaultLoadedRange(now), current.navigation.loadedRange)
    }

    @Test
    fun storageFailureIsLoggedOnceAndRetryLoadsTheDayWhileKeepingTheOldWindow() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val oldReading = reading("now", now - HOUR_MS, 100.0)
        val date = LocalDate.of(2026, 12, 10)
        val oldPoint = ChartPoint.from(oldReading)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = DomainError.Storage(IllegalStateException("disk broken 124 mg/dL"))
        }
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val state = initialNowState(now).also { flow ->
            flow.value = flow.value.copy(
                points = listOf(oldPoint),
                isLoading = false,
                navigation = ChartNavigationState(loadedRange = chartDefaultLoadedRange(now)),
            )
        }
        val controller = createController(
            repository,
            FakeClock(now),
            state,
            ControllerTestDeps(logger = logger, idGenerator = idGenerator),
        )
        val oldViewport = state.value.viewport
        val oldRange = state.value.navigation.loadedRange

        controller.jumpToDay(date)
        runCurrent()

        val failed = state.value
        assertTrue(failed.loadError)
        assertFalse(failed.isLoading)
        assertEquals(oldViewport, failed.viewport)
        assertEquals(listOf(oldPoint), failed.points)
        assertEquals(oldRange, failed.navigation.loadedRange)
        assertFalse(failed.navigation.customRange)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(now, record.utcEpochMs)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        val error = assertNotNull(record.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("disk broken"))

        repository.windowFailure = null
        val loaded = reading("old", epochMs(2026, 12, 10, 12, 0), 124.0)
        repository.windowFlow = { flow { emit(listOf(loaded)) } }
        assertTrue(controller.retryDayLoad())
        runCurrent()

        val retried = state.value
        assertFalse(retried.loadError)
        assertEquals(chartDayViewport(date), retried.viewport)
        assertEquals(listOf(ChartPoint.from(loaded)), retried.points)
        assertEquals(chartDayLoadedRange(date), retried.navigation.loadedRange)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun unexpectedFailureIsLoggedOnceAndKeepsTheOldWindow() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = IllegalStateException("boom 124 mg/dL")
        }
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(
            repository,
            FakeClock(now),
            state,
            ControllerTestDeps(logger = logger, idGenerator = idGenerator),
        )
        val oldViewport = state.value.viewport

        controller.jumpToDay(LocalDate.of(2026, 12, 10))
        runCurrent()

        assertTrue(state.value.loadError)
        assertEquals(oldViewport, state.value.viewport)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        val error = assertNotNull(record.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("boom"))
    }

    @Test
    fun onlyAnOlderDayLoadMarksTheStateAsDayLoading() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val gate = CompletableDeferred<Unit>()
        val oldReading = reading("old", epochMs(2026, 12, 10, 12, 0), 124.0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFlow = {
                flow {
                    gate.await()
                    emit(listOf(oldReading))
                }
            }
        }
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(repository, FakeClock(now), state)

        controller.jumpToDay(LocalDate.of(2026, 12, 13))
        assertFalse(state.value.isLoading)
        assertFalse(state.value.isLoadingDay)

        controller.jumpToDay(LocalDate.of(2026, 12, 10))
        runCurrent()
        assertTrue(state.value.isLoading)
        assertTrue(state.value.isLoadingDay)

        gate.complete(Unit)
        runCurrent()
        assertFalse(state.value.isLoading)
        assertFalse(state.value.isLoadingDay)
    }

    @Test
    fun cancellationIsRethrownInsteadOfLoggedOrTurnedIntoALoadError() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = CancellationException("cancelled")
        }
        val logger = FakeLogger()
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(
            repository,
            FakeClock(now),
            state,
            ControllerTestDeps(logger = logger),
        )

        controller.jumpToDay(LocalDate.of(2026, 12, 10))
        runCurrent()

        assertTrue(logger.records.isEmpty())
        assertFalse(state.value.loadError)
    }

    @Test
    fun aNewerJumpCancelsAnOlderLoadAndIgnoresItsLateCompletion() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val dateOne = LocalDate.of(2026, 12, 10)
        val dateTwo = LocalDate.of(2026, 12, 8)
        val oldReading = reading("old", epochMs(2026, 12, 10, 12, 0), 100.0)
        val newReading = reading("new", epochMs(2026, 12, 8, 12, 0), 130.0)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var calls = 0
        var firstCancelled = false
        val repository = ChartFakeGlucoseRepository().apply {
            windowFlow = { _ ->
                when (++calls) {
                    1 -> flow {
                        try {
                            firstGate.await()
                            emit(listOf(oldReading))
                        } finally {
                            firstCancelled = true
                        }
                    }
                    else -> flow {
                        secondGate.await()
                        emit(listOf(newReading))
                    }
                }
            }
        }
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(repository, FakeClock(now), state)

        controller.jumpToDay(dateOne)
        runCurrent()
        assertFalse(firstCancelled)

        controller.jumpToDay(dateTwo)
        runCurrent()
        assertTrue(firstCancelled)

        firstGate.complete(Unit)
        secondGate.complete(Unit)
        runCurrent()

        val current = state.value
        assertEquals(chartDayViewport(dateTwo), current.viewport)
        assertEquals(chartDayLoadedRange(dateTwo), current.navigation.loadedRange)
        assertEquals(listOf(ChartPoint.from(newReading)), current.points)
        assertFalse(current.isLoading)
        assertFalse(current.loadError)
    }

    @Test
    fun datePickerAndFullscreenStateSurviveThroughNavigationActions() = runTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val state = initialNowState(now).also { it.value = it.value.copy(isLoading = false) }
        val controller = createController(ChartFakeGlucoseRepository(), FakeClock(now), state)

        controller.handle(ChartNavigationAction.DatePickerVisibilityChanged(true))
        assertTrue(state.value.navigation.datePickerVisible)
        controller.handle(ChartNavigationAction.DatePickerVisibilityChanged(false))
        assertFalse(state.value.navigation.datePickerVisible)
        controller.handle(ChartNavigationAction.DateSelected(LocalDate.of(2026, 12, 14)))
        assertFalse(state.value.navigation.datePickerVisible)
        assertEquals(chartDayViewport(LocalDate.of(2026, 12, 14)), state.value.viewport)
        controller.handle(ChartNavigationAction.FullscreenChanged(true))
        assertTrue(state.value.navigation.fullscreen)
        controller.handle(ChartNavigationAction.FullscreenChanged(false))
        assertFalse(state.value.navigation.fullscreen)
    }

    private fun initialNowState(now: Long): MutableStateFlow<ChartUiState> =
        MutableStateFlow(
            ChartUiState(
                span = ChartSpan.SIX_HOURS,
                viewport = ChartViewport.endingAt(now, ChartSpan.SIX_HOURS),
                followingNow = true,
                isLoading = true,
                navigation = ChartNavigationState(loadedRange = chartDefaultLoadedRange(now)),
            ),
        )

    private data class ControllerTestDeps(
        val logger: FakeLogger = FakeLogger(),
        val idGenerator: FakeIdGenerator = FakeIdGenerator(),
        val insulin: FakeInsulinRepository = FakeInsulinRepository(),
        val meals: ChartFakeMealRepository = ChartFakeMealRepository(),
    )

    private fun TestScope.createController(
        repository: ChartFakeGlucoseRepository,
        clock: FakeClock,
        state: MutableStateFlow<ChartUiState>,
        deps: ControllerTestDeps = ControllerTestDeps(),
    ): ChartNavigationController = ChartNavigationController(
        dependencies = ChartDependencies(
            observeChartWindow = ObserveChartWindowUseCase(repository, deps.insulin, deps.meals),
            observeReadings = ObserveGlucoseReadingsUseCase(repository),
            observeDisplayUnit = ObserveDisplayUnitUseCase(SettingsFakeRepository()),
            idGenerator = deps.idGenerator,
            logger = deps.logger,
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        ),
        scope = backgroundScope,
        state = state,
    )

    private fun chartDayViewport(date: LocalDate): ChartViewport =
        ChartViewport.day(
            dayStartUtcMs = chartStartOfDayUtcMs(date),
            dayEndUtcMs = chartStartOfDayUtcMs(date.plusDays(1)),
        )

    private fun chartDayLoadedRange(date: LocalDate): ChartLoadedRange =
        ChartLoadedRange(
            fromUtcMs = chartStartOfDayUtcMs(date.minusDays(1)),
            toUtcMs = chartStartOfDayUtcMs(date.plusDays(2)),
        )

    private fun chartStartOfDayUtcMs(date: LocalDate): Long =
        date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun insulinRecord(id: String, utcEpochMs: Long, dose: Double): InsulinRecord =
        InsulinRecord(
            id = id,
            insulinId = "fiasp",
            category = InsulinCategory.BOLUS,
            dose = InsulinUnits(dose),
            eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
            injectionSite = null,
            injectionSide = null,
            isAirShot = false,
            source = SourceId.LOCAL_COMPANION,
            externalId = null,
            updatedAtMs = 0L,
        )

    private fun mealReading(
        id: String,
        utcEpochMs: Long,
        text: String,
        carbsGrams: Double?,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = carbsGrams,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val HOUR_MS = 3_600_000L
    }
}
