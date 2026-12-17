package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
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
        val useCase = useCase(FixedGlucoseRepository(readings))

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
        val glucose = RecordingGlucoseRepository(FixedGlucoseRepository(readings))
        val insulin = RecordingInsulinRepository(FakeInsulinRepository())
        val meals = RecordingMealRepository(FakeMealRepository())
        val useCase = ObserveChartWindowUseCase(glucose, insulin, meals)

        val window = useCase(1_000, 2_000).first()

        assertEquals(1_000L to 2_001L, glucose.between)
        assertEquals(1_000L to 2_001L, insulin.between)
        assertEquals(1_000L to 2_001L, meals.between)
        assertEquals(listOf("from", "to"), window.readings.map { it.id })
    }

    @Test
    fun saturatesTheExclusiveUpperBoundAtLongMaxValue() = runTest {
        val glucose = RecordingGlucoseRepository(FixedGlucoseRepository(listOf(reading("inside", 2_000))))
        val insulin = RecordingInsulinRepository(FakeInsulinRepository())
        val meals = RecordingMealRepository(FakeMealRepository())
        val useCase = ObserveChartWindowUseCase(glucose, insulin, meals)

        val window = useCase(1_000, Long.MAX_VALUE).first()

        assertEquals(1_000L to Long.MAX_VALUE, glucose.between)
        assertEquals(1_000L to Long.MAX_VALUE, insulin.between)
        assertEquals(1_000L to Long.MAX_VALUE, meals.between)
        assertEquals(listOf("inside"), window.readings.map { it.id })
    }

    @Test
    fun ordersReadingsByTimeThenId() = runTest {
        val readings = listOf(
            reading("b", 2_000),
            reading("z", 1_000),
            reading("a", 1_000),
        )
        val useCase = useCase(FixedGlucoseRepository(readings))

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
        val useCase = useCase(FixedGlucoseRepository(readings))

        val window = useCase(0, 2_000).first()

        assertEquals(listOf("ok", "lo", "hi", "out"), window.readings.map { it.id })
    }

    @Test
    fun returnsDosesAndMealsInsideTheClosedWindowAndOrdersByTimeThenId() = runTest {
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    dose("dose-b", 2_000),
                    dose("dose-z", 1_000),
                    dose("dose-a", 1_000),
                    dose("dose-before", 999),
                    dose("dose-after", 2_001),
                ),
            )
        }
        val meals = FakeMealRepository().apply {
            emitMeals(
                listOf(
                    meal("meal-b", 2_000, carbsGrams = 45.0),
                    meal("meal-z", 1_000, carbsGrams = null),
                    meal("meal-a", 1_000, carbsGrams = 20.0),
                    meal("meal-before", 999),
                    meal("meal-after", 2_001),
                ),
            )
        }
        val useCase = useCase(FakeGlucoseRepository(), insulin, meals)

        val window = useCase(1_000, 2_000).first()

        assertEquals(listOf("dose-a", "dose-z", "dose-b"), window.doses.map { it.id })
        assertEquals(listOf("meal-a", "meal-z", "meal-b"), window.meals.map { it.id })
        assertEquals(45.0, window.meals.last().meal.carbsGrams)
    }

    @Test
    fun hidesAirShotsFromTheChartWindow() = runTest {
        val insulin = FakeInsulinRepository().apply {
            emitDoses(
                listOf(
                    dose("bolus", 1_100),
                    dose("air-shot", 1_200, isAirShot = true),
                    dose("basal", 1_300, category = InsulinCategory.BASAL),
                ),
            )
        }
        val useCase = useCase(FakeGlucoseRepository(), insulin, FakeMealRepository())

        val window = useCase(1_000, 2_000).first()

        assertEquals(listOf("bolus", "basal"), window.doses.map { it.id })
    }

    @Test
    fun updatesReactivelyWhenAReadingIsWritten() = runTest {
        val repository = FakeGlucoseRepository()
        val useCase = useCase(repository)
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
    fun updatesReactivelyWhenDosesAndMealsAreWritten() = runTest {
        val insulin = FakeInsulinRepository()
        val meals = FakeMealRepository()
        val useCase = useCase(FakeGlucoseRepository(), insulin, meals)
        val emissions = mutableListOf<ChartWindow>()
        val job = launch { useCase(1_000, 2_000).take(3).toList(emissions) }
        runCurrent()

        insulin.emitDoses(listOf(dose("new-dose", 1_200)))
        runCurrent()
        meals.emitMeals(listOf(meal("new-meal", 1_500, carbsGrams = 30.0)))
        runCurrent()
        job.join()

        assertEquals(3, emissions.size)
        assertTrue(emissions[0].doses.isEmpty() && emissions[0].meals.isEmpty())
        assertEquals(listOf("new-dose"), emissions[1].doses.map { it.id })
        assertEquals(listOf("new-meal"), emissions[2].meals.map { it.id })
        assertEquals(listOf("new-dose"), emissions[2].doses.map { it.id })
    }

    @Test
    fun hidesReadingsOutsideTheWindowOnEveryEmission() = runTest {
        val repository = FakeGlucoseRepository()
        repository.save(reading("outside-before", 3_000))
        val useCase = useCase(repository)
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

    private fun useCase(
        glucose: GlucoseRepository,
        insulin: InsulinRepository = FakeInsulinRepository(),
        meals: MealRepository = FakeMealRepository(),
    ): ObserveChartWindowUseCase = ObserveChartWindowUseCase(glucose, insulin, meals)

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

    private fun dose(
        id: String,
        utcEpochMs: Long,
        category: InsulinCategory = InsulinCategory.BOLUS,
        isAirShot: Boolean = false,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = category,
        dose = InsulinUnits(4.0),
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 1_000,
    )

    private fun meal(
        id: String,
        utcEpochMs: Long,
        carbsGrams: Double? = null,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = "Lunch",
            components = emptyList(),
            reportedCarbsGrams = carbsGrams,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(utcEpochMs = utcEpochMs, utcOffsetSeconds = 0),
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

private class RecordingInsulinRepository(
    private val delegate: FakeInsulinRepository,
) : InsulinRepository by delegate {
    var between: Pair<Long, Long>? = null
        private set

    override fun observeDosesBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<InsulinRecord>> {
        between = fromUtcEpochMs to toUtcEpochMs
        return delegate.observeDosesBetween(fromUtcEpochMs, toUtcEpochMs)
    }
}

private class RecordingMealRepository(
    private val delegate: FakeMealRepository,
) : MealRepository by delegate {
    var between: Pair<Long, Long>? = null
        private set

    override fun observeMealsBetween(
        fromUtcEpochMs: Long,
        toUtcEpochMs: Long,
    ): Flow<List<MealReading>> {
        between = fromUtcEpochMs to toUtcEpochMs
        return delegate.observeMealsBetween(fromUtcEpochMs, toUtcEpochMs)
    }
}
