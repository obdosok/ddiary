package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class ObserveHomeUseCaseTest {
    private val clock = FakeClock(epochMs = NOW)
    private val glucose = FakeGlucoseRepository()
    private val insulin = FakeInsulinRepository()
    private val meal = FakeMealRepository()
    private val useCase = ObserveHomeUseCase(glucose, insulin, meal, clock)

    @Test
    fun emptyDiaryYieldsEmptyHome() = runTest {
        val home = useCase().first()

        assertNull(home.latestGlucose)
        assertNull(home.latestManualGlucose)
        assertNull(home.lastInsulin)
        assertEquals(0.0, home.insulinLast24h.units)
        assertTrue(home.latestRecords.isEmpty())
    }

    @Test
    fun lastInsulinAndTotalExcludeAirShots() = runTest {
        insulin.emitDoses(
            listOf(
                dose("air-shot-newest", NOW - 1_000L, doseUnits = 0.5, isAirShot = true),
                dose("last", NOW - 22 * MINUTE_MS, doseUnits = 4.0),
                dose("older", NOW - 2 * HOUR_MS, doseUnits = 14.0),
            ),
        )

        val home = useCase().first()

        assertEquals("last", home.lastInsulin?.id)
        assertEquals(18.0, home.insulinLast24h.units)
        assertEquals(listOf("last", "older"), home.latestRecords.map { (it as HomeRecord.Insulin).record.id })
    }

    @Test
    fun aLaterBasalDoseLeavesTheLastBolusOnTheTile() = runTest {
        insulin.emitDoses(
            listOf(
                dose("older-bolus", NOW - 5 * HOUR_MS, doseUnits = 3.0),
                dose("bolus", NOW - 4 * HOUR_MS, doseUnits = 7.0),
                basalDose("basal-1", NOW - 3 * HOUR_MS, doseUnits = 22.0),
                basalDose("basal-2", NOW - 2 * HOUR_MS, doseUnits = 22.0),
                basalDose("basal-3", NOW - HOUR_MS, doseUnits = 22.0),
            ),
        )

        val home = useCase().first()

        assertEquals("bolus", home.lastInsulin?.id)
        assertEquals(7.0, home.lastInsulin?.dose?.units)
        assertEquals(listOf("basal-3", "basal-2", "basal-1"), home.latestRecords.map(::homeRecordId))
    }

    @Test
    fun onlyBasalDosesLeaveNoLastInsulin() = runTest {
        insulin.emitDoses(listOf(basalDose("basal", NOW - HOUR_MS, doseUnits = 22.0)))

        assertNull(useCase().first().lastInsulin)
    }

    @Test
    fun anAirShotAndADeletedBolusAreNeverTheLastInsulin() = runTest {
        insulin.emitDoses(
            listOf(
                dose("kept", NOW - 3 * HOUR_MS, doseUnits = 4.0),
                dose("deleted", NOW - 2 * HOUR_MS, doseUnits = 5.0),
                dose("air-shot", NOW - HOUR_MS, doseUnits = 2.0, isAirShot = true),
            ),
        )
        insulin.softDelete("deleted", NOW)

        assertEquals("kept", useCase().first().lastInsulin?.id)
    }

    @Test
    fun theNewestBolusWinsATieOnEventTimeById() = runTest {
        insulin.emitDoses(
            listOf(dose("a", NOW - HOUR_MS), dose("b", NOW - HOUR_MS), dose("old", NOW - 2 * HOUR_MS)),
        )

        assertEquals("b", useCase().first().lastInsulin?.id)
    }

    @Test
    fun carbsLast24hSumsOnlyActiveMealsInsideTheWindowAndSkipsMealsWithoutCarbs() = runTest {
        meal.emitMeals(
            listOf(
                mealReading("too-old", NOW - 24 * HOUR_MS - 1, carbs = 100.0),
                mealReading("start-edge", NOW - 24 * HOUR_MS, carbs = 10.1),
                mealReading("inside", NOW - 12 * HOUR_MS, carbs = 20.2),
                mealReading("no-carbs", NOW - 6 * HOUR_MS, carbs = null),
                mealReading("deleted", NOW - 3 * HOUR_MS, carbs = 1_000.0),
                mealReading("end-edge", NOW, carbs = 30.3),
                mealReading("after-now", NOW + 1, carbs = 400.0),
            ),
        )
        meal.markDeletedByUser("deleted")

        assertEquals(60.6, useCase().first().carbsLast24h)
    }

    @Test
    fun carbsLast24hIsZeroWithNoMeals() = runTest {
        assertEquals(0.0, useCase().first().carbsLast24h)
    }

    @Test
    fun twentyFourHourWindowIncludesBothEndsAndExcludesOutside() = runTest {
        insulin.emitDoses(
            listOf(
                dose("too-old", NOW - 24 * HOUR_MS - 1, doseUnits = 1.0),
                dose("start-edge", NOW - 24 * HOUR_MS, doseUnits = 2.0),
                dose("inside", NOW - 12 * HOUR_MS, doseUnits = 4.0),
                dose("end-edge", NOW, doseUnits = 8.0),
                dose("after-now", NOW + 1, doseUnits = 16.0),
            ),
        )

        val home = useCase().first()

        assertEquals(14.0, home.insulinLast24h.units)
    }

    @Test
    fun totalSumsDecimalDosesWithoutFloatingPointDrift() = runTest {
        insulin.emitDoses(
            listOf(
                dose("a", NOW - 3 * HOUR_MS, doseUnits = 0.1),
                dose("b", NOW - 2 * HOUR_MS, doseUnits = 0.2),
                dose("c", NOW - HOUR_MS, doseUnits = 1.1),
            ),
        )

        val home = useCase().first()

        assertEquals(1.4, home.insulinLast24h.units)
    }

    @Test
    fun last24hTotalCountsOnlyBolusDoses() = runTest {
        insulin.emitDoses(
            listOf(
                dose("bolus", NOW - 2 * HOUR_MS, doseUnits = 4.0),
                basalDose("basal", NOW - HOUR_MS, doseUnits = 10.0),
            ),
        )

        val home = useCase().first()

        assertEquals(4.0, home.insulinLast24h.units)
        assertEquals("bolus", home.lastInsulin?.id)
        assertEquals(listOf("basal", "bolus"), home.latestRecords.map(::homeRecordId))
    }

    @Test
    fun last24hTotalIsZeroWithOnlyBasalDoses() = runTest {
        insulin.emitDoses(
            listOf(
                basalDose("basal-start", NOW - 24 * HOUR_MS, doseUnits = 10.0),
                basalDose("basal-end", NOW, doseUnits = 10.0),
            ),
        )

        val home = useCase().first()

        assertEquals(0.0, home.insulinLast24h.units)
    }

    @Test
    fun latestRecordsMixGlucoseAndInsulinByUtcInstantNotLocalTimeAndKeepThree() = runTest {
        // Local wall-clock times would order 10:00+02:00 (12:00 local) before the newer UTC rows.
        glucose.emit(
            listOf(
                reading("glucose-10-utc", NOW - 2 * HOUR_MS, SourceId.MANUAL, offsetSeconds = 7_200),
                reading("glucose-11-utc", NOW - HOUR_MS, SourceId.MANUAL, offsetSeconds = 3_600),
                reading("cgm-newest", NOW - 1_000L, SourceId.CGM_DIRECT),
            ),
        )
        insulin.emitDoses(
            listOf(
                dose("insulin-09-utc", NOW - 3 * HOUR_MS, offsetSeconds = 7_200),
                dose("insulin-10-30-utc", NOW - 90 * MINUTE_MS, offsetSeconds = -18_000),
            ),
        )

        val home = useCase().first()

        assertEquals("cgm-newest", home.latestGlucose?.id)
        assertEquals("glucose-11-utc", home.latestManualGlucose?.id)
        assertEquals(
            listOf("glucose-11-utc", "insulin-10-30-utc", "glucose-10-utc"),
            home.latestRecords.map { record ->
                when (record) {
                    is HomeRecord.Glucose -> record.reading.id
                    is HomeRecord.Insulin -> record.record.id
                    is HomeRecord.Meal -> record.meal.id
                }
            },
        )
    }

    @Test
    fun latestRecordsIncludeImportedMeals() = runTest {
        glucose.emit(listOf(reading("glucose", NOW - 3 * HOUR_MS, SourceId.MANUAL)))
        insulin.emitDoses(listOf(dose("insulin", NOW - HOUR_MS)))
        meal.emitMeals(
            listOf(
                mealReading("meal", NOW - 2 * HOUR_MS),
                mealReading("older-meal", NOW - 4 * HOUR_MS),
            ),
        )

        val home = useCase().first()

        assertEquals(listOf("insulin", "meal", "glucose"), home.latestRecords.map(::homeRecordId))
        val mealRecord = assertIs<HomeRecord.Meal>(home.latestRecords[1])
        assertEquals("meal", mealRecord.meal.id)
    }

    @Test
    fun lastMealIsTheNewestActiveMealAcrossManualAndImported() = runTest {
        meal.emitMeals(
            listOf(
                mealReading("older", NOW - 4 * HOUR_MS),
                mealReading("manual-middle", NOW - 2 * HOUR_MS, SourceId.MANUAL),
                mealReading("newest", NOW - HOUR_MS),
            ),
        )

        val home = useCase().first()

        assertEquals("newest", home.lastMeal?.id)
    }

    @Test
    fun deletedNewestMealFallsBackToThePreviousOne() = runTest {
        meal.emitMeals(
            listOf(
                mealReading("previous", NOW - 2 * HOUR_MS),
                mealReading("deleted", NOW - HOUR_MS),
            ),
        )
        meal.markDeletedByUser("deleted")

        val home = useCase().first()

        assertEquals("previous", home.lastMeal?.id)
    }

    @Test
    fun importedMealWithoutCarbsKeepsNullCarbsInsteadOfZero() = runTest {
        meal.emitMeals(
            listOf(
                MealReading(
                    id = "imported-no-carbs",
                    meal = MealRecord(text = "", components = emptyList(), source = SourceId.LOCAL_COMPANION),
                    eventTime = EventTime(NOW - MINUTE_MS, 0),
                    externalId = "ext-imported-no-carbs",
                    updatedAtMs = NOW,
                    sourceRevision = 1L,
                ),
            ),
        )

        val home = useCase().first()

        assertEquals("imported-no-carbs", home.lastMeal?.id)
        assertNull(home.lastMeal?.meal?.carbsGrams)
    }

    @Test
    fun noActiveMealLeavesLastMealNull() = runTest {
        assertNull(useCase().first().lastMeal)
    }

    @Test
    fun refreshSlidesThe24HourWindowFromTheCurrentClock() = runTest {
        insulin.emitDoses(
            listOf(
                dose("leaving", NOW - 24 * HOUR_MS, doseUnits = 4.0),
                dose("staying", NOW - HOUR_MS, doseUnits = 2.0),
            ),
        )
        val refresh = MutableStateFlow(0L)
        val homes = mutableListOf<HomeReadModel>()
        val collector = launch(UnconfinedTestDispatcher(testScheduler)) {
            useCase(refresh).collect { homes += it }
        }
        assertEquals(6.0, homes.last().insulinLast24h.units)

        clock.epochMs = NOW + 2 * HOUR_MS
        refresh.value = 1L

        assertEquals(2.0, homes.last().insulinLast24h.units)
        collector.cancel()
    }

    @Test
    fun neverSubscribesToTheWholeTableObservations() = runTest {
        glucose.emit(
            listOf(
                reading("manual", NOW - HOUR_MS, SourceId.MANUAL),
                reading("cgm", NOW - 1_000L, SourceId.CGM_DIRECT),
            ),
        )
        insulin.emitDoses(listOf(dose("insulin", NOW - MINUTE_MS)))
        val failingGlucose = object : GlucoseRepository by glucose {
            override fun observeReadings(): Flow<List<GlucoseReading>> =
                error("whole-table glucose observation must not be used")

            override fun observeAuditReadings(): Flow<List<GlucoseReading>> =
                error("audit glucose observation must not be used")
        }
        val failingInsulin = object : InsulinRepository by insulin {
            override fun observeVisibleDoses(): Flow<List<InsulinRecord>> =
                error("whole-table insulin observation must not be used")
        }

        val home = ObserveHomeUseCase(failingGlucose, failingInsulin, meal, clock)().first()

        assertEquals("manual", home.latestManualGlucose?.id)
        assertEquals("insulin", home.lastInsulin?.id)
        assertEquals(4.0, home.insulinLast24h.units)
    }

    @Test
    fun latestGlucoseHeaderComesFromTheBoundedLatestReadingRead() = runTest {
        val known = reading("bounded-latest", NOW - MINUTE_MS, SourceId.LOCAL_COMPANION)
        var observeReadingsCalled = false
        val boundedGlucose = object : GlucoseRepository by glucose {
            override fun observeReadings(): Flow<List<GlucoseReading>> {
                observeReadingsCalled = true
                error("whole-table glucose observation must not be used for the header")
            }

            override fun observeLatestReading(): Flow<GlucoseReading?> = flowOf(known)
        }

        val home = ObserveHomeUseCase(boundedGlucose, insulin, meal, clock)().first()

        assertEquals(known, home.latestGlucose)
        assertTrue(!observeReadingsCalled)
    }

    @Test
    fun latestGlucoseIsTheNewestStandardVisibleReadingOfAnySource() = runTest {
        glucose.emit(
            listOf(
                reading("companion-older", NOW - 10 * MINUTE_MS, SourceId.LOCAL_COMPANION),
                reading("manual-newer", NOW - 5 * MINUTE_MS, SourceId.MANUAL),
                reading(
                    "implausible-newest",
                    NOW - 1_000L,
                    SourceId.LOCAL_COMPANION,
                    status = GlucosePlausibilityStatus.IMPLAUSIBLE,
                ),
            ),
        )

        val home = useCase().first()

        assertEquals("manual-newer", home.latestGlucose?.id)
        assertEquals("manual-newer", home.latestManualGlucose?.id)
    }

    private fun reading(
        id: String,
        utcEpochMs: Long,
        source: SourceId,
        offsetSeconds: Int = 0,
        status: GlucosePlausibilityStatus = GlucosePlausibilityStatus.OK,
    ): GlucoseReading = GlucoseReading(
        id = id,
        value = GlucoseValue.fromMgDl(124.0),
        status = status,
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        source = source,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun mealReading(
        id: String,
        utcEpochMs: Long,
        source: SourceId = SourceId.LOCAL_COMPANION,
        carbs: Double? = 41.0,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = "beet soup",
            components = if (source == SourceId.MANUAL) listOf(beetSoup) else emptyList(),
            reportedCarbsGrams = carbs,
            source = source,
        ),
        eventTime = EventTime(utcEpochMs, 0),
        externalId = if (source == SourceId.MANUAL) null else "ext-$id",
        updatedAtMs = utcEpochMs,
        sourceRevision = 1L,
    )

    private fun homeRecordId(record: HomeRecord): String = when (record) {
        is HomeRecord.Glucose -> record.reading.id
        is HomeRecord.Insulin -> record.record.id
        is HomeRecord.Meal -> record.meal.id
    }

    private fun dose(
        id: String,
        utcEpochMs: Long,
        doseUnits: Double = 4.0,
        offsetSeconds: Int = 0,
        isAirShot: Boolean = false,
    ): InsulinRecord = InsulinRecord(
        id = id,
        insulinId = "fiasp",
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(doseUnits),
        eventTime = EventTime(utcEpochMs, offsetSeconds),
        injectionSite = null,
        injectionSide = null,
        isAirShot = isAirShot,
        source = SourceId.MANUAL,
        externalId = null,
        updatedAtMs = utcEpochMs,
    )

    private fun basalDose(
        id: String,
        utcEpochMs: Long,
        doseUnits: Double = 4.0,
    ): InsulinRecord = dose(id, utcEpochMs, doseUnits).copy(category = InsulinCategory.BASAL)

    private val beetSoup = MealComponent(
        name = "Beet soup",
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbsGrams = 41.0, proteinGrams = 2.0, fatGrams = 1.0),
    )

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
        const val NOW = 1_800_000_000_000L
    }
}
