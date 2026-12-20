package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.GlucoseRepository
import com.ddiary.diary.GlucoseSample
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ObservePeriodMetricsUseCaseTest {
    private val now = PERIOD_NOW

    private fun reading(id: String, ageMs: Long, mgDl: Double) = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = now - ageMs, utcOffsetSeconds = 0),
        source = SourceId.CGM_DIRECT,
        externalId = null,
        updatedAtMs = 1_000L,
    )

    private fun kotlinx.coroutines.test.TestScope.useCase(
        repository: GlucoseRepository,
        store: FakeLevelBSettingsStore,
    ) = ObservePeriodMetricsUseCase(
        glucoseRepository = repository,
        settings = store,
        observeTargetRange = ObserveTargetRangeUseCase(store),
        clock = FixedClock(now),
        computeDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    @Test
    fun usesTheDefaultPeriodWhenNoneIsSaved() = runTest {
        val repository = FakeGlucoseRepository().apply { emit(listOf(reading("a", 10_000, 120.0))) }

        val result = useCase(repository, FakeLevelBSettingsStore()).invoke().first()

        assertEquals(AnalyticsPeriod.DEFAULT, result.period)
        assertEquals(1, result.filledSlots)
        assertEquals(now, result.windowEndUtcMs)
    }

    @Test
    fun selectingAPeriodSavesItAndRecomputes() = runTest {
        val store = FakeLevelBSettingsStore()
        val useCase = useCase(FakeGlucoseRepository(), store)
        val emissions = mutableListOf<PeriodMetrics>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { useCase().collect { emissions += it } }
        runCurrent()

        useCase.selectPeriod(AnalyticsPeriod.DAYS_30)
        runCurrent()

        assertEquals(listOf(AnalyticsPeriod.DAYS_30), store.savedPeriods)
        assertEquals(listOf(AnalyticsPeriod.DAYS_14, AnalyticsPeriod.DAYS_30), emissions.map { it.period })
        job.cancel()
    }

    @Test
    fun aTargetRangeChangeRecomputes() = runTest {
        val repository = FakeGlucoseRepository().apply { emit(listOf(reading("a", 10_000, 100.0))) }
        val store = FakeLevelBSettingsStore()
        val useCase = useCase(repository, store)
        val emissions = mutableListOf<PeriodMetrics>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { useCase().collect { emissions += it } }
        runCurrent()

        store.emit(TargetRange(GlucoseValue.fromMgDl(120.0), GlucoseValue.fromMgDl(180.0)))
        runCurrent()

        assertEquals(listOf(1.0, 0.0), emissions.map { it.inRange })
        job.cancel()
    }

    @Test
    fun refreshReadsAgain() = runTest {
        val repository = FakeGlucoseRepository()
        val useCase = useCase(repository, FakeLevelBSettingsStore())
        val emissions = mutableListOf<PeriodMetrics>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { useCase().collect { emissions += it } }
        runCurrent()
        repository.emit(listOf(reading("a", 10_000, 120.0)))

        useCase.refresh()
        runCurrent()

        assertEquals(listOf(0, 1), emissions.map { it.filledSlots })
        job.cancel()
    }

    @Test
    fun aNewerPeriodCancelsTheOlderComputation() = runTest {
        val store = FakeLevelBSettingsStore()
        val gate = CompletableDeferred<Unit>()
        val repository = GatedRepository(FakeGlucoseRepository(), gate)
        val useCase = useCase(repository, store)
        val emissions = mutableListOf<PeriodMetrics>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { useCase().collect { emissions += it } }
        runCurrent()
        assertEquals(1, repository.reads.size)

        repository.gated = false
        useCase.selectPeriod(AnalyticsPeriod.DAYS_90)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(AnalyticsPeriod.DAYS_90), emissions.map { it.period })
        job.cancel()
    }

    @Test
    fun aFailingPeriodSaveSurfacesFromSelectPeriodUnchanged() = runTest {
        val cause = IllegalStateException("store")
        val store = FakeLevelBSettingsStore().apply { failure = cause }

        val thrown = assertFailsWith<IllegalStateException> {
            useCase(FakeGlucoseRepository(), store).selectPeriod(AnalyticsPeriod.DAYS_30)
        }

        assertSame(cause, thrown)
        assertEquals(emptyList(), store.savedPeriods)
    }

    @Test
    fun storageFailuresPropagate() = runTest {
        val repository = object : GlucoseRepository by FakeGlucoseRepository() {
            override suspend fun readAutomaticSamplesBetween(
                fromUtcEpochMs: Long,
                toUtcEpochMs: Long,
            ): List<GlucoseSample> = error("storage")
        }

        assertFailsWith<IllegalStateException> { useCase(repository, FakeLevelBSettingsStore())().first() }
    }

    @Test
    fun theWindowIsReadFromNowMinusPeriodToNow() = runTest {
        val repository = GatedRepository(FakeGlucoseRepository(), CompletableDeferred(Unit))
        useCase(repository, FakeLevelBSettingsStore())().first()

        assertEquals(listOf(now - 14 * MS_PER_DAY to now), repository.reads)
    }

    private class GatedRepository(
        private val delegate: FakeGlucoseRepository,
        private val gate: CompletableDeferred<Unit>,
    ) : GlucoseRepository by delegate {
        var gated = true
        val reads = mutableListOf<Pair<Long, Long>>()

        override suspend fun readAutomaticSamplesBetween(
            fromUtcEpochMs: Long,
            toUtcEpochMs: Long,
        ): List<GlucoseSample> {
            reads += fromUtcEpochMs to toUtcEpochMs
            if (gated) gate.await()
            return delegate.readAutomaticSamplesBetween(fromUtcEpochMs, toUtcEpochMs)
        }
    }
}
