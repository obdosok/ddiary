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
    fun automaticReadingAtFifteenMinutesStillShowsTheRangeStatus() {
        val reading = reading("r", base, mgDl = 60.0)

        assertEquals(
            RangeStatus.BELOW,
            latestRangeStatus(reading, TargetRange.DEFAULT, base + FIFTEEN_MINUTES_MS),
        )
    }

    @Test
    fun automaticReadingPastFifteenMinutesIsStale() {
        val reading = reading("r", base, mgDl = 60.0)

        assertNull(latestRangeStatus(reading, TargetRange.DEFAULT, base + FIFTEEN_MINUTES_MS + 1_000L))
    }

    @Test
    fun oldManualFingerstickStillShowsItsStatus() {
        val manual = reading("manual", base, mgDl = 60.0, source = SourceId.MANUAL)

        assertEquals(
            RangeStatus.BELOW,
            latestRangeStatus(manual, TargetRange.DEFAULT, base + 3 * HOUR_MS),
        )
    }

    @Test
    fun loReadingIsBelowAndHiReadingIsAbove() {
        val lo = reading("lo", base, mgDl = 100.0, status = GlucosePlausibilityStatus.LO)
        val hi = reading("hi", base, mgDl = 100.0, status = GlucosePlausibilityStatus.HI)

        assertEquals(RangeStatus.BELOW, latestRangeStatus(lo, TargetRange.DEFAULT, base))
        assertEquals(RangeStatus.ABOVE, latestRangeStatus(hi, TargetRange.DEFAULT, base))
    }

    @Test
    fun noReadingIsNull() {
        assertNull(latestRangeStatus(null, TargetRange.DEFAULT, base))
    }

    @Test
    fun manualFingerstickNewerThanCgmGivesItsStatus() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(
            listOf(
                reading("cgm", base - 60_000L, mgDl = 120.0),
                reading("manual", base, mgDl = 60.0, source = SourceId.MANUAL),
            ),
        )
        val clock = VirtualTimeClock(base, testScheduler)

        assertEquals(
            RangeStatus.BELOW,
            useCase(repository, FakeLevelBSettingsStore(), clock)().first(),
        )
    }

    @Test
    fun oldManualReadingStillShowsAfterTicks() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(listOf(reading("manual", base - HOUR_MS, mgDl = 60.0, source = SourceId.MANUAL)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = useCase(repository, FakeLevelBSettingsStore(), clock)
        val emissions = mutableListOf<RangeStatus?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(RangeStatus.BELOW, emissions.last())

        advanceTimeBy(2 * refreshMs)
        runCurrent()

        assertEquals(RangeStatus.BELOW, emissions.last())
        job.cancel()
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
        const val HOUR_MS = 60L * 60L * 1_000L
    }
}
