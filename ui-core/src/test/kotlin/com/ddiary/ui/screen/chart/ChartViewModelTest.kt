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
import com.ddiary.domain.glucose.DisplayUnit
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import com.ddiary.ui.chart.ChartEmptyState
import com.ddiary.ui.chart.ChartEvent
import com.ddiary.ui.chart.ChartEventKind
import com.ddiary.ui.chart.ChartPoint
import com.ddiary.ui.chart.ChartSpan
import com.ddiary.ui.chart.ChartViewport
import com.ddiary.ui.screen.composer.FakeInsulinRepository
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import com.ddiary.ui.screen.settings.SettingsFakeRepository
import com.ddiary.ui.time.DeviceZoneLocalDateTimeConverter
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ChartViewModelTest {
    @Test
    fun defaultsToSixHoursEndingNowAndLoadsTheChartWindowPoints() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val reading = reading("a", now - HOUR_MS, 124.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(reading)) }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChartSpan.SIX_HOURS, state.span)
        assertEquals(ChartViewport.endingAt(now, ChartSpan.SIX_HOURS), state.viewport)
        assertEquals(listOf(ChartPoint.from(reading)), state.points)
        assertEquals(DisplayUnit.MG_DL, state.displayUnit)
        assertTrue(state.followingNow)
        assertNull(state.emptyState)
        assertFalse(state.isLoading)
        assertFalse(state.loadError)
    }

    @Test
    fun carriesDoseAndMealEventsAndHidesAirShots() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("a", now - HOUR_MS, 124.0)))
        }
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    bolusRecord("bolus", now - 2 * HOUR_MS, 4.0),
                    bolusRecord("air-shot", now - 90 * MINUTE_MS, 0.5, isAirShot = true),
                    basalRecord("basal", now - HOUR_MS, 12.0),
                ),
            )
        }
        val meals = ChartFakeMealRepository().apply {
            emit(
                listOf(
                    mealReading("meal-b", now - 3 * HOUR_MS, "Dinner", 60.0),
                    mealReading("meal-a", now - 3 * HOUR_MS, "Breakfast", null),
                    mealReading("old-meal", now - 4 * DAY_MS, "Old", 20.0),
                ),
            )
        }
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(insulin = insulin, meals = meals),
        )
        advanceUntilIdle()

        val events = viewModel.state.value.events
        assertEquals(listOf("meal-a", "meal-b", "bolus", "basal"), events.map { it.id })
        assertEquals(
            listOf(ChartEventKind.MEAL, ChartEventKind.MEAL, ChartEventKind.BOLUS, ChartEventKind.BASAL),
            events.map { it.kind },
        )
        val bolus = events.single { it.id == "bolus" }
        assertEquals(ChartEvent.from(bolusRecord("bolus", now - 2 * HOUR_MS, 4.0)), bolus)
        assertEquals(4.0, requireNotNull(bolus.dose).units)
        assertEquals(12.0, requireNotNull(events.single { it.id == "basal" }.dose).units)
        val mealWithoutCarbs = events.single { it.id == "meal-a" }
        assertEquals("Breakfast", mealWithoutCarbs.mealText)
        assertNull(mealWithoutCarbs.carbsGrams)
        assertEquals(60.0, events.single { it.id == "meal-b" }.carbsGrams)
    }

    @Test
    fun chartEventsUpdateReactively() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val insulin = FakeInsulinRepository()
        val meals = ChartFakeMealRepository()
        val viewModel = createViewModel(
            ChartFakeGlucoseRepository(),
            clock = FakeClock(now),
            deps = ChartTestDeps(insulin = insulin, meals = meals),
        )
        advanceUntilIdle()
        assertTrue(viewModel.state.value.events.isEmpty())

        insulin.emitDoses(listOf(bolusRecord("bolus", now - HOUR_MS, 4.0)))
        advanceUntilIdle()
        assertEquals(listOf("bolus"), viewModel.state.value.events.map { it.id })

        meals.emit(listOf(mealReading("meal", now - HOUR_MS, "Lunch", 45.0)))
        advanceUntilIdle()
        assertEquals(listOf("bolus", "meal"), viewModel.state.value.events.map { it.id })
    }

    @Test
    fun selectingASpanChangesTheSpanAndReturnsTheWindowToNow() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val clock = FakeClock(now)
        val viewModel = createViewModel(ChartFakeGlucoseRepository(), clock = clock)
        advanceUntilIdle()

        clock.epochMs = now + 2 * HOUR_MS
        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChartSpan.THREE_HOURS, state.span)
        assertEquals(ChartViewport.endingAt(now + 2 * HOUR_MS, ChartSpan.THREE_HOURS), state.viewport)
        assertFalse(state.isLoading)
    }

    @Test
    fun theWindowEndsAtNowAndFollowsNewReadings() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val clock = FakeClock(now)
        val first = reading("a", now - HOUR_MS, 100.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(first)) }
        val viewModel = createViewModel(repository, clock = clock)
        advanceUntilIdle()
        assertEquals(ChartViewport.endingAt(now, ChartSpan.SIX_HOURS), viewModel.state.value.viewport)

        clock.epochMs = now + TEN_MINUTES_MS
        val second = reading("b", clock.epochMs, 130.0)
        repository.emit(listOf(first, second))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChartViewport.endingAt(clock.epochMs, ChartSpan.SIX_HOURS), state.viewport)
        assertEquals(
            listOf(first.eventTime.utcEpochMs, second.eventTime.utcEpochMs),
            state.points.map { it.utcMs },
        )
    }

    @Test
    fun panningMovesTheWindowAndStopsFollowing() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val viewModel = createViewModel(ChartFakeGlucoseRepository(), clock = FakeClock(now))
        advanceUntilIdle()

        viewModel.onPan(-2 * HOUR_MS)

        val state = viewModel.state.value
        assertFalse(state.followingNow)
        assertEquals(now - 8 * HOUR_MS, state.viewport?.startUtcMs)
        assertEquals(now - 2 * HOUR_MS, state.viewport?.endUtcMs)
        assertEquals(ChartSpan.SIX_HOURS, state.span)

        viewModel.onPan(10 * HOUR_MS)
        assertEquals(ChartViewport.endingAt(now, ChartSpan.SIX_HOURS), viewModel.state.value.viewport)
        assertTrue(viewModel.state.value.followingNow)
    }

    @Test
    fun aNewEmissionLeavesTheWindowWhereTheUserPannedIt() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val clock = FakeClock(now)
        val first = reading("a", now - 2 * HOUR_MS, 100.0)
        val repository = ChartFakeGlucoseRepository().apply { emit(listOf(first)) }
        val viewModel = createViewModel(repository, clock = clock)
        advanceUntilIdle()
        viewModel.onPan(-HOUR_MS)
        val panned = viewModel.state.value.viewport

        clock.epochMs = now + TEN_MINUTES_MS
        val second = reading("b", clock.epochMs, 130.0)
        repository.emit(listOf(first, second))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(panned, state.viewport)
        assertFalse(state.followingNow)
        assertEquals(listOf(first.eventTime.utcEpochMs, second.eventTime.utcEpochMs), state.points.map { it.utcMs })
    }

    @Test
    fun nowReturnsToNowWithTheCurrentSpanAndFollowsAgain() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val clock = FakeClock(now)
        val repository = ChartFakeGlucoseRepository()
        val viewModel = createViewModel(repository, clock = clock)
        advanceUntilIdle()
        viewModel.onZoom(0.75, now - 3 * HOUR_MS)
        viewModel.onPan(-HOUR_MS)
        assertFalse(viewModel.state.value.followingNow)

        clock.epochMs = now + 30 * MINUTE_MS
        viewModel.onNow()

        val stateAfterNow = viewModel.state.value
        assertEquals(ChartViewport.endingAt(clock.epochMs, (4.5 * HOUR_MS).toLong()), stateAfterNow.viewport)
        assertTrue(stateAfterNow.followingNow)
        assertNull(stateAfterNow.span)

        clock.epochMs += TEN_MINUTES_MS
        val reading = reading("a", clock.epochMs, 120.0)
        repository.emit(listOf(reading))
        advanceUntilIdle()

        val stateAfterEmission = viewModel.state.value
        assertEquals(ChartViewport.endingAt(clock.epochMs, (4.5 * HOUR_MS).toLong()), stateAfterEmission.viewport)
        assertTrue(stateAfterEmission.followingNow)
    }

    @Test
    fun aChipReturnsTheWindowToNowAndFollowsAgain() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val clock = FakeClock(now)
        val repository = ChartFakeGlucoseRepository()
        val viewModel = createViewModel(repository, clock = clock)
        advanceUntilIdle()
        viewModel.onPan(-3 * HOUR_MS)

        clock.epochMs = now + HOUR_MS
        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChartViewport.endingAt(clock.epochMs, ChartSpan.THREE_HOURS), state.viewport)
        assertEquals(ChartSpan.THREE_HOURS, state.span)
        assertTrue(state.followingNow)
    }

    @Test
    fun zoomingChangesTheSpanMatchingChipAndStopsFollowingWhenTheEndMoves() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val viewModel = createViewModel(ChartFakeGlucoseRepository(), clock = FakeClock(now))
        advanceUntilIdle()

        viewModel.onZoom(0.75, now - 3 * HOUR_MS)

        val state = viewModel.state.value
        val viewport = assertNotNull(state.viewport)
        assertEquals((4.5 * HOUR_MS).toLong(), viewport.spanMillis)
        assertEquals(now - (5.25 * HOUR_MS).toLong(), viewport.startUtcMs)
        assertEquals(now - (0.75 * HOUR_MS).toLong(), viewport.endUtcMs)
        assertNull(state.span)
        assertFalse(state.followingNow)
    }

    @Test
    fun zoomingAtNowKeepsFollowingAndSelectsTheMatchingChip() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val viewModel = createViewModel(ChartFakeGlucoseRepository(), clock = FakeClock(now))
        advanceUntilIdle()

        viewModel.onZoom(0.5, now)

        val state = viewModel.state.value
        assertEquals(ChartViewport.endingAt(now, ChartSpan.THREE_HOURS), state.viewport)
        assertEquals(ChartSpan.THREE_HOURS, state.span)
        assertTrue(state.followingNow)
    }

    @Test
    fun minimapTapCentresTheWindowAndClampsToTheLoadedRange() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val viewModel = createViewModel(ChartFakeGlucoseRepository(), clock = FakeClock(now))
        advanceUntilIdle()

        val target = now - 2 * DAY_MS
        viewModel.onMinimapTap(target)

        val centred = assertNotNull(viewModel.state.value.viewport)
        assertEquals(target - 3 * HOUR_MS, centred.startUtcMs)
        assertEquals(target + 3 * HOUR_MS, centred.endUtcMs)
        assertFalse(viewModel.state.value.followingNow)
        assertEquals(ChartSpan.SIX_HOURS, viewModel.state.value.span)

        viewModel.onMinimapTap(now - 10 * DAY_MS)
        val oldest = assertNotNull(viewModel.state.value.viewport)
        assertEquals(now - 3 * DAY_MS, oldest.startUtcMs)
        assertEquals(now - 3 * DAY_MS + 6 * HOUR_MS, oldest.endUtcMs)

        viewModel.onMinimapTap(now - HOUR_MS)
        val atNow = assertNotNull(viewModel.state.value.viewport)
        assertEquals(ChartViewport.endingAt(now, ChartSpan.SIX_HOURS), atNow)
        assertTrue(viewModel.state.value.followingNow)
    }

    @Test
    fun withReadingsInTheWindowTheAllReadingsFlowIsNotSubscribed() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("a", now - HOUR_MS, 124.0)))
        }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()

        assertEquals(0, repository.allReadingsSubscriptions)
        assertNull(viewModel.state.value.emptyState)
    }

    @Test
    fun noReadingsAtAllShowsTheNoDataSourceEmptyState() = runChartTest {
        val repository = ChartFakeGlucoseRepository()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(epochMs(2026, 12, 15, 16, 0)),
        )
        advanceUntilIdle()

        assertEquals(ChartEmptyState.NO_DATA_SOURCE, viewModel.state.value.emptyState)
        assertEquals(1, repository.allReadingsSubscriptions)
    }

    @Test
    fun anEmptyWindowWithOnlyOlderReadingsShowsTheNoReadingsInWindowState() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("older", now - 4 * DAY_MS, 120.0)))
        }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()

        assertEquals(ChartEmptyState.NO_READINGS_IN_WINDOW, viewModel.state.value.emptyState)
        assertEquals(1, repository.allReadingsSubscriptions)
    }

    @Test
    fun aReadingOutsideTheVisibleWindowShowsTheNoReadingsInWindowState() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("old", now - DAY_MS, 120.0)))
        }
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        advanceUntilIdle()
        assertEquals(ChartEmptyState.NO_READINGS_IN_WINDOW, viewModel.state.value.emptyState)

        viewModel.selectSpan(ChartSpan.THREE_DAYS)
        advanceUntilIdle()
        assertNull(viewModel.state.value.emptyState)
    }

    @Test
    fun theDisplayUnitFollowsTheObservedSetting() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("a", now - HOUR_MS, 124.0)))
        }
        val settings = SettingsFakeRepository(initial = DisplayUnit.MG_DL)
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(settings = settings),
        )
        advanceUntilIdle()
        assertEquals(DisplayUnit.MG_DL, viewModel.state.value.displayUnit)
        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        advanceUntilIdle()
        val viewport = viewModel.state.value.viewport
        viewModel.onChartNavigation(ChartNavigationAction.FullscreenChanged(true))

        settings.setDisplayUnit(DisplayUnit.MMOL_L)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(DisplayUnit.MMOL_L, state.displayUnit)
        assertEquals(1, state.points.size)
        assertEquals(ChartSpan.THREE_HOURS, state.span)
        assertEquals(viewport, state.viewport)
        assertTrue(state.navigation.fullscreen)
    }

    @Test
    fun aStorageFailureIsLoggedOnceWithItsTraceIdAndSetsTheLoadError() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = DomainError.Storage(IllegalStateException("disk broken 124 mg/dL"))
        }
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(logger = logger, idGenerator = idGenerator),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
        assertEquals(Severity.ERROR, record.severity)
        assertEquals(now, record.utcEpochMs)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        val error = assertNotNull(record.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("disk broken"))
    }

    @Test
    fun anUnexpectedFailureIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = IllegalStateException("boom 124 mg/dL")
        }
        val logger = FakeLogger()
        val idGenerator = FakeIdGenerator()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(epochMs(2026, 12, 15, 16, 0)),
            deps = ChartTestDeps(logger = logger, idGenerator = idGenerator),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
        assertEquals(idGenerator.issued[0], record.traceId.value)
        val error = assertNotNull(record.error)
        assertFalse(error.stackTrace.contains("124"))
        assertFalse(error.stackTrace.contains("boom"))
    }

    @Test
    fun onRetryLoadAfterAFailureClearsTheErrorAndLoadsAgain() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = IllegalStateException("first failed")
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(logger = logger),
        )
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loadError)

        repository.windowFailure = null
        val loaded = reading("a", now - HOUR_MS, 124.0)
        repository.emit(listOf(loaded))
        viewModel.onRetryLoad()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loadError)
        assertFalse(state.isLoading)
        assertNull(state.emptyState)
        assertEquals(listOf(ChartPoint.from(loaded)), state.points)
        assertEquals(1, logger.records.size)
    }

    @Test
    fun aFailureOfTheAllReadingsObservationIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            readingsFailure = DomainError.Storage(IllegalStateException("all readings broken 124"))
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(epochMs(2026, 12, 15, 16, 0)),
            deps = ChartTestDeps(logger = logger),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
    }

    @Test
    fun aFailureOfTheMealObservationIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val meals = ChartFakeMealRepository().apply {
            failure = DomainError.Storage(IllegalStateException("meals broken 124"))
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            ChartFakeGlucoseRepository(),
            clock = FakeClock(epochMs(2026, 12, 15, 16, 0)),
            deps = ChartTestDeps(logger = logger, meals = meals),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
        assertFalse(assertNotNull(record.error).stackTrace.contains("meals broken"))
    }

    @Test
    fun aFailureOfTheDisplayUnitObservationIsLoggedOnceAndSetsTheLoadError() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(reading("a", now - HOUR_MS, 124.0)))
        }
        val settings = SettingsFakeRepository().apply {
            observeUnitFailure = DomainError.Storage(IllegalStateException("unit broken 124"))
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(now),
            deps = ChartTestDeps(settings = settings, logger = logger),
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.isLoading)
        val record = logger.records.single()
        assertEquals("ui.chart_load_failed", record.eventCode.value)
    }

    @Test
    fun aCancellationIsRethrownInsteadOfLoggedOrTurnedIntoAnError() = runChartTest {
        val repository = ChartFakeGlucoseRepository().apply {
            windowFailure = CancellationException("cancelled")
        }
        val logger = FakeLogger()
        val viewModel = createViewModel(
            repository,
            clock = FakeClock(epochMs(2026, 12, 15, 16, 0)),
            deps = ChartTestDeps(logger = logger),
        )
        advanceUntilIdle()

        assertTrue(logger.records.isEmpty())
        assertFalse(viewModel.state.value.loadError)
    }

    @Test
    fun aSpanChangeCancelsThePreviousWindowObservationAndIgnoresLateEmissions() = runChartTest {
        val now = epochMs(2026, 12, 15, 16, 0)
        val oldReading = reading("old", now - HOUR_MS, 100.0)
        val newReading = reading("new", now - 2 * HOUR_MS, 120.0)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        var calls = 0
        var firstCancelled = false
        val repository = ChartFakeGlucoseRepository().apply {
            emit(listOf(oldReading, newReading))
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
        val viewModel = createViewModel(repository, clock = FakeClock(now))
        runCurrent()
        assertFalse(firstCancelled)

        viewModel.selectSpan(ChartSpan.THREE_HOURS)
        runCurrent()
        assertTrue(firstCancelled)

        firstGate.complete(Unit)
        runCurrent()
        assertEquals(ChartSpan.THREE_HOURS, viewModel.state.value.span)

        secondGate.complete(Unit)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(ChartSpan.THREE_HOURS, state.span)
        assertEquals(
            listOf(newReading.eventTime.utcEpochMs),
            state.points.map { it.utcMs },
        )
        assertFalse(state.isLoading)
    }

    private data class ChartTestDeps(
        val settings: SettingsFakeRepository = SettingsFakeRepository(),
        val logger: FakeLogger = FakeLogger(),
        val idGenerator: FakeIdGenerator = FakeIdGenerator(),
        val insulin: FakeInsulinRepository = FakeInsulinRepository(),
        val meals: ChartFakeMealRepository = ChartFakeMealRepository(),
    )

    private fun createViewModel(
        repository: ChartFakeGlucoseRepository,
        clock: FakeClock,
        deps: ChartTestDeps = ChartTestDeps(),
    ): ChartViewModel = ChartViewModel(
        ChartDependencies(
            observeChartWindow = ObserveChartWindowUseCase(repository, deps.insulin, deps.meals),
            observeReadings = ObserveGlucoseReadingsUseCase(repository),
            observeDisplayUnit = ObserveDisplayUnitUseCase(deps.settings),
            idGenerator = deps.idGenerator,
            logger = deps.logger,
            clock = clock,
            localDateTimeConverter = DeviceZoneLocalDateTimeConverter(ZoneOffset.UTC),
        ),
    )

    private fun bolusRecord(
        id: String,
        utcEpochMs: Long,
        dose: Double,
        isAirShot: Boolean = false,
    ): InsulinRecord = insulinRecord(id, utcEpochMs, InsulinCategory.BOLUS, dose, isAirShot)

    private fun basalRecord(
        id: String,
        utcEpochMs: Long,
        dose: Double,
        isAirShot: Boolean = false,
    ): InsulinRecord = insulinRecord(id, utcEpochMs, InsulinCategory.BASAL, dose, isAirShot)

    private fun insulinRecord(
        id: String,
        utcEpochMs: Long,
        category: InsulinCategory,
        dose: Double,
        isAirShot: Boolean,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = category,
        dose = InsulinUnits(dose),
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 3_600),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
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
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 3_600),
        externalId = null,
        updatedAtMs = 0L,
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
        eventTime = EventTime(utcEpochMs, utcOffsetSeconds = 3_600),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun runChartTest(block: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            block()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val TEN_MINUTES_MS = 10 * MINUTE_MS
        const val HOUR_MS = 60 * MINUTE_MS
        const val DAY_MS = 24 * HOUR_MS
    }
}
