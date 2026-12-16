package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ObserveChartWindowUseCaseTest {
    @Test
    fun returnsReadingsInclusiveOfBothWindowEdges() = runTest {
        val readings = listOf(
            reading("before", 999),
            reading("from", 1_000),
            reading("inside", 1_500),
            reading("to", 2_000),
            reading("after", 2_001),
        )
        val useCase = ObserveChartWindowUseCase(FixedGlucoseRepository(readings))

        val window = useCase(1_000, 2_000).first()

        assertEquals(listOf("from", "inside", "to"), window.readings.map { it.id })
    }

    @Test
    fun usesTheBoundedHalfOpenReadAndWidensTheInclusiveEndByOneMillisecond() = runTest {
        val readings = listOf(
            reading("from", 1_000),
            reading("to", 2_000),
            reading("after", 2_001),
        )
        val repository = RecordingGlucoseRepository(FixedGlucoseRepository(readings))
        val useCase = ObserveChartWindowUseCase(repository)

        val window = useCase(1_000, 2_000).first()

        assertEquals(1_000L to 2_001L, repository.between)
        assertEquals(listOf("from", "to"), window.readings.map { it.id })
    }

    @Test
    fun saturatesTheExclusiveUpperBoundAtLongMaxValue() = runTest {
        val repository = RecordingGlucoseRepository(FixedGlucoseRepository(listOf(reading("inside", 2_000))))
        val useCase = ObserveChartWindowUseCase(repository)

        val window = useCase(1_000, Long.MAX_VALUE).first()

        assertEquals(1_000L to Long.MAX_VALUE, repository.between)
        assertEquals(listOf("inside"), window.readings.map { it.id })
    }

    @Test
    fun ordersByTimeThenId() = runTest {
        val readings = listOf(
            reading("b", 2_000),
            reading("z", 1_000),
            reading("a", 1_000),
        )
        val useCase = ObserveChartWindowUseCase(FixedGlucoseRepository(readings))

        val window = useCase(1_000, 2_000).first()

        assertEquals(listOf("a", "z", "b"), window.readings.map { it.id })
    }

    @Test
    fun excludesImplausibleButKeepsLoHiAndOutOfRange() = runTest {
        val readings = listOf(
            reading("ok", 1_000, GlucosePlausibilityStatus.OK),
            reading("implausible", 1_100, GlucosePlausibilityStatus.IMPLAUSIBLE),
            reading("lo", 1_200, GlucosePlausibilityStatus.LO),
            reading("hi", 1_300, GlucosePlausibilityStatus.HI),
            reading("out", 1_400, GlucosePlausibilityStatus.OUT_OF_RANGE),
        )
        val useCase = ObserveChartWindowUseCase(FixedGlucoseRepository(readings))

        val window = useCase(0, 2_000).first()

        assertEquals(listOf("ok", "lo", "hi", "out"), window.readings.map { it.id })
    }

    @Test
    fun updatesReactivelyWhenAReadingIsWritten() = runTest {
        val repository = FakeGlucoseRepository()
        val useCase = ObserveChartWindowUseCase(repository)
        val emissions = mutableListOf<ChartWindow>()
        val job = launch { useCase(1_000, 2_000).take(2).toList(emissions) }
        runCurrent()

        repository.save(reading("new", 1_500))
        runCurrent()
        job.join()

        assertEquals(2, emissions.size)
        assertTrue(emissions[0].readings.isEmpty())
        assertEquals(listOf("new"), emissions[1].readings.map { it.id })
    }

    @Test
    fun hidesReadingsOutsideTheWindowOnEveryEmission() = runTest {
        val repository = FakeGlucoseRepository()
        repository.save(reading("outside-before", 3_000))
        val useCase = ObserveChartWindowUseCase(repository)
        val emissions = mutableListOf<ChartWindow>()
        val job = launch { useCase(1_000, 2_000).take(2).toList(emissions) }
        runCurrent()

        repository.save(reading("outside-after", 3_500))
        runCurrent()
        job.join()

        assertEquals(2, emissions.size)
        assertTrue(emissions[0].readings.isEmpty())
        assertTrue(emissions[1].readings.isEmpty())
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(126.0),
        status = status,
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = 1_000,
    )
}

private class RecordingGlucoseRepository(
    private val delegate: FixedGlucoseRepository,
) : GlucoseRepository by delegate {
    var between: Pair<Long, Long>? = null
        private set

    override fun observeReadingsFrom(fromUtcEpochMs: Long): Flow<List<GlucoseReading>> =
        error("ObserveChartWindowUseCase must use the bounded range read")

    override fun observeReadingsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<GlucoseReading>> {
        between = fromUtcEpochMs to toUtcEpochMs
        return delegate.observeReadingsBetween(fromUtcEpochMs, toUtcEpochMs)
    }
}
