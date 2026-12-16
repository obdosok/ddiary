package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveLatestRangeStatusUseCaseTest {
    private val base = 300_000_000L
    private val refreshMs = 30_000L

    @Test
    fun freshReadingAtFifteenMinutesStillShowsTheRangeStatus() {
        val reading = reading("r", base, mgDl = 60.0)

        assertEquals(
            RangeStatus.BELOW,
            latestRangeStatus(listOf(reading), TargetRange.DEFAULT, base + FIFTEEN_MINUTES_MS),
        )
    }

    @Test
    fun readingOlderThanFifteenMinutesIsStale() {
        val reading = reading("r", base, mgDl = 60.0)

        assertNull(latestRangeStatus(listOf(reading), TargetRange.DEFAULT, base + FIFTEEN_MINUTES_MS + 60_000L))
    }

    @Test
    fun loReadingIsBelowAndHiReadingIsAbove() {
        val lo = reading("lo", base, mgDl = 100.0, status = GlucosePlausibilityStatus.LO)
        val hi = reading("hi", base, mgDl = 100.0, status = GlucosePlausibilityStatus.HI)

        assertEquals(RangeStatus.BELOW, latestRangeStatus(listOf(lo), TargetRange.DEFAULT, base))
        assertEquals(RangeStatus.ABOVE, latestRangeStatus(listOf(hi), TargetRange.DEFAULT, base))
    }

    @Test
    fun manualReadingsAreIgnored() {
        val manual = reading("manual", base, mgDl = 60.0, source = SourceId.MANUAL)
        val automatic = reading("auto", base - 60_000L, mgDl = 120.0)

        assertEquals(
            RangeStatus.IN_RANGE,
            latestRangeStatus(listOf(manual, automatic), TargetRange.DEFAULT, base),
        )
    }

    @Test
    fun implausibleReadingsAreIgnored() {
        val implausible = reading("bad", base, mgDl = 60.0, status = GlucosePlausibilityStatus.IMPLAUSIBLE)
        val automatic = reading("auto", base - 60_000L, mgDl = 200.0)

        assertEquals(
            RangeStatus.ABOVE,
            latestRangeStatus(listOf(implausible, automatic), TargetRange.DEFAULT, base),
        )
    }

    @Test
    fun futureReadingsAreIgnored() {
        val future = reading("future", base + 60_000L, mgDl = 60.0)
        val automatic = reading("auto", base, mgDl = 120.0)

        assertEquals(
            RangeStatus.IN_RANGE,
            latestRangeStatus(listOf(future, automatic), TargetRange.DEFAULT, base),
        )
    }

    @Test
    fun noEligibleReadingIsNull() {
        assertNull(latestRangeStatus(emptyList(), TargetRange.DEFAULT, base))
    }

    @Test
    fun emitsOnSubscriptionAndRecoloursWhenTheRangeChanges() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("now", base, mgDl = 100.0)))
        val store = FakeLevelBSettingsStore()
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, store, clock)
        val emissions = mutableListOf<RangeStatus?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(RangeStatus.IN_RANGE, emissions.last())

        store.emit(
            TargetRange(
                low = GlucoseValue.fromMgDl(120.0),
                high = GlucoseValue.fromMgDl(180.0),
            ),
        )
        runCurrent()

        assertEquals(RangeStatus.BELOW, emissions.last())
        job.cancel()
    }

    @Test
    fun turnsNullAsTheReadingAges() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("now", base, mgDl = 120.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock)
        val emissions = mutableListOf<RangeStatus?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(RangeStatus.IN_RANGE, emissions.last())

        advanceTimeBy(FIFTEEN_MINUTES_MS + 60_000L)
        runCurrent()

        assertNull(emissions.last())
        job.cancel()
    }

    @Test
    fun emitsNullForNoReadings() = runTest {
        val repository = FakeGlucoseRepository()
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock)

        assertNull(useCase().first())
    }

    private fun useCase(
        repository: FakeGlucoseRepository,
        store: LevelBSettingsStore,
        clock: VirtualTimeClock,
    ): ObserveLatestRangeStatusUseCase = ObserveLatestRangeStatusUseCase(
        glucoseRepository = repository,
        observeTargetRange = ObserveTargetRangeUseCase(store),
        clock = clock,
        refreshIntervalMs = refreshMs,
    )

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
        source: SourceId = SourceId.CGM_DIRECT,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = status,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = source,
        externalId = null,
        updatedAtMs = 1_000L,
    )

    private companion object {
        const val FIFTEEN_MINUTES_MS = 15L * 60L * 1_000L
    }
}
