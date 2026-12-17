package com.ddiary.insights

import com.ddiary.diary.GlucoseReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveGlucoseTrendUseCaseTest {
    private val base = 300_000_000L

    @Test
    fun emitsTrendOnSubscription() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = ObserveGlucoseTrendUseCase(repository, clock)

        val result = assertNotNull(useCase().first())

        assertEquals(5.0, result.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.RISING, result.arrow)
    }

    @Test
    fun updatesWhenANewReadingArrives() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = ObserveGlucoseTrendUseCase(repository, clock)
        val emissions = mutableListOf<GlucoseTrend?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(TrendArrow.RISING, assertNotNull(emissions.last()).arrow)

        repository.emit(fiveMinuteSeries(listOf(115.0, 115.0, 115.0, 110.0)))
        runCurrent()

        val updated = assertNotNull(emissions.last())
        assertEquals(-5.0, updated.delta5MgDl, DELTA_TOLERANCE)
        assertEquals(TrendArrow.FALLING, updated.arrow)
        job.cancel()
    }

    @Test
    fun turnsNullAfterLatestAgesPastSixMinutesWithNoNewReading() = runTest {
        val repository = FakeGlucoseRepository()
        repository.emit(fiveMinuteSeries(listOf(110.0, 110.0, 110.0, 115.0)))
        val clock = VirtualTimeClock(base, testScheduler)
        val useCase = ObserveGlucoseTrendUseCase(repository, clock)
        val emissions = mutableListOf<GlucoseTrend?>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase().collect { emissions += it }
        }
        runCurrent()
        assertEquals(TrendArrow.RISING, assertNotNull(emissions.last()).arrow)

        advanceTimeBy(SIX_MINUTES_MS)
        runCurrent()
        assertEquals(TrendArrow.RISING, assertNotNull(emissions.last()).arrow)

        advanceTimeBy(REFRESH_INTERVAL_MS)
        runCurrent()

        assertNull(emissions.last())
        job.cancel()
    }

    private fun fiveMinuteSeries(
        values: List<Double>,
        latestUtcEpochMs: Long = base,
        sourceChannel: String? = DEFAULT_CHANNEL,
    ): List<GlucoseReading> = values.mapIndexed { index, mgDl ->
        val stepsBeforeLatest = values.lastIndex - index
        reading(
            id = "reading-$index",
            utcEpochMs = latestUtcEpochMs - stepsBeforeLatest * FIVE_MINUTES_MS,
            mgDl = mgDl,
            sourceChannel = sourceChannel,
        )
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        mgDl: Double,
        sourceChannel: String? = DEFAULT_CHANNEL,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.CGM_DIRECT,
        externalId = null,
        updatedAtMs = 1_000L,
        sourceChannel = sourceChannel,
    )

    private companion object {
        const val REFRESH_INTERVAL_MS = 30L * 1_000L
        const val FIVE_MINUTES_MS = 5L * 60L * 1_000L
        const val SIX_MINUTES_MS = 6L * 60L * 1_000L
        const val DELTA_TOLERANCE = 1e-9
        const val DEFAULT_CHANNEL = "sensor-1"
    }
}
