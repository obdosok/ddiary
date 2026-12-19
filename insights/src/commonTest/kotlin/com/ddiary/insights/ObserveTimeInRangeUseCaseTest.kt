package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveTimeInRangeUseCaseTest {
    private val base = 300_000_000L
    private val refreshMs = 5L * 60L * 1_000L

    @Test
    fun emitsOnSubscription() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("now", base, mgDl = 120.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock)

        val result = useCase().first()

        assertEquals(TimeInRange.Measured(percent = 100, coverage = 1.0 / 288), result)
    }

    @Test
    fun recomputesWhenANewReadingArrives() = runTest {
        val repository = FakeGlucoseRepository()
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock)
        val emissions = mutableListOf<TimeInRange>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(TimeInRange.NoData, emissions.last())

        repository.emit(listOf(reading("now", base, mgDl = 120.0)))
        runCurrent()

        assertEquals(TimeInRange.Measured(100, 1.0 / 288), emissions.last())
        job.cancel()
    }

    @Test
    fun recomputesWhenTheTargetRangeChanges() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("now", base, mgDl = 100.0)))
        val store = FakeLevelBSettingsStore()
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, store, clock)
        val emissions = mutableListOf<TimeInRange>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(TimeInRange.Measured(100, 1.0 / 288), emissions.last())

        store.emit(
            TargetRange(
                low = GlucoseValue.fromMgDl(120.0),
                high = GlucoseValue.fromMgDl(180.0),
            ),
        )
        runCurrent()

        assertEquals(TimeInRange.Measured(0, 1.0 / 288, belowShare = 1.0, aboveShare = 0.0), emissions.last())
        job.cancel()
    }

    @Test
    fun reportsTheUnroundedSharesBelowAndAboveTheRange() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                reading("low", base, mgDl = 60.0),
                reading("in", base - SLOT_MS, mgDl = 100.0),
                reading("high", base - 2 * SLOT_MS, mgDl = 200.0),
            ),
        )
        val useCase = useCase(repository, FakeLevelBSettingsStore(), VirtualTimeClock(base, testScheduler))

        val result = useCase().first()

        assertEquals(TimeInRange.Measured(33, 3.0 / 288, belowShare = 1.0 / 3, aboveShare = 1.0 / 3), result)
    }

    @Test
    fun reWindowsAfterTheRefreshInterval() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("ageing", base - DAY_MS + 1_000L, mgDl = 120.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock, refreshMs)
        val emissions = mutableListOf<TimeInRange>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(TimeInRange.Measured(100, 1.0 / 288), emissions.last())

        advanceTimeBy(refreshMs)
        runCurrent()

        assertEquals(TimeInRange.NoData, emissions.last())
        job.cancel()
    }

    private fun useCase(
        repository: FakeGlucoseRepository,
        store: LevelBSettingsStore,
        clock: VirtualTimeClock,
        refreshIntervalMs: Long = refreshMs,
    ): ObserveTimeInRangeUseCase = ObserveTimeInRangeUseCase(
        glucoseRepository = repository,
        observeTargetRange = ObserveTargetRangeUseCase(store),
        clock = clock,
        refreshIntervalMs = refreshIntervalMs,
    )

    private fun reading(id: String, utcEpochMs: Long, mgDl: Double): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.CGM_DIRECT,
        externalId = null,
        updatedAtMs = 1_000L,
    )

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1_000L
    }
}
