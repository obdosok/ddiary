package com.ddiary.app.full

import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.MealRecord
import com.ddiary.forecast.ForecastContext
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.GlucoseForecastEngine
import com.ddiary.forecast.MealSpeedClass
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealCarbs
import com.ddiary.model.ModelSnapshotService
import com.ddiary.ui.full.home.HomeIobState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

/** The Home COB tile is the forecast's not-yet-absorbed carbs for the same meals (T10.62, spec 6.5). */
class HomeCobMatchesForecastTest {
    private val clock = CgmTestClock()
    private val logger = CgmTestLogger()
    private val contexts = mutableListOf<ForecastContext>()

    private val engine = object : GlucoseForecastEngine {
        override val modelId = "capture"
        override val modelVersion = 1

        override fun forecast(context: ForecastContext): ForecastResult {
            contexts += context
            return ForecastResult(emptyList(), modelId, modelVersion, emptyList(), ForecastHealth.OK, null)
        }
    }

    private fun meal(ageMin: Long, carbs: Double, fat: Double?, protein: Double?) = MealReading(
        id = "m$ageMin",
        meal = MealRecord(
            text = "meal",
            components = emptyList(),
            reportedCarbsGrams = carbs,
            reportedProteinGrams = protein,
            reportedFatGrams = fat,
        ),
        eventTime = EventTime(clock.nowMs - ageMin * MINUTE, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = clock.nowMs,
    )

    private fun snapshots(meals: ShellFakeMealRepository) = ModelSnapshotService(
        IobInsulin(), meals, IobProfile(), logger, CgmTestIds(), ::absorptionTauFor,
    )

    /** Home's COB and the COB of the meals exactly as the forecast classified them, as NetEffect builds them. */
    private fun homeAndForecastCob(readings: List<MealReading>): Pair<Double, Double> = runBlocking {
        val repository = ShellFakeMealRepository().also { repo -> readings.forEach { repo.insertManual(it) } }
        val service = snapshots(repository)
        val home = HomeIobSource(
            snapshots = service,
            changes = flow { },
            clock = clock,
            offsets = ZeroOffsets,
            logger = logger,
            idGenerator = CgmTestIds(),
        ).states(HOUR_MS).first()
        val sources = ForecastSources(
            readingsBetween = { _, _ -> flowOf(emptyList()) },
            mealsBetween = { from, to -> repository.observeMealsBetween(from, to) },
            snapshotAt = service::snapshotAt,
        )
        ForecastProvider(
            changes = flow { },
            sources = sources,
            engine = engine,
            clock = clock,
            failures = AlertFailureLog(logger, clock, CgmTestIds()),
        ).run()
        val forecastMeals = contexts.single().meals
            .map { MealCarbs(it.timeMs, it.carbsGrams, it.speedClass.absorptionTauMinutes) }
        assertIs<HomeIobState.Measured>(home).cobGrams to CarbsOnBoard.at(clock.nowMs, forecastMeals)
    }

    @Test
    fun aFastMealGivesTheSameCob() {
        val (home, forecast) = homeAndForecastCob(listOf(meal(ageMin = 60, carbs = 50.0, fat = 5.0, protein = 5.0)))
        assertEquals(forecast, home, TOLERANCE)
        assertEquals(MealSpeedClass.FAST, contexts.single().meals.single().speedClass)
    }

    @Test
    fun aSlowMealGivesTheSameCobAndMoreThanTheFastOne() {
        val (home, forecast) = homeAndForecastCob(listOf(meal(ageMin = 60, carbs = 50.0, fat = 25.0, protein = 25.0)))
        assertEquals(forecast, home, TOLERANCE)
        assertEquals(MealSpeedClass.SLOW, contexts.single().meals.single().speedClass)
        val fastCob = CarbsOnBoard.at(clock.nowMs, listOf(MealCarbs(clock.nowMs - 60 * MINUTE, 50.0, FAST_TAU)))
        assertNotEquals(fastCob, home, TOLERANCE)
    }

    @Test
    fun aMealWithNoFatOrProteinIsFastInBothPaths() {
        val (home, forecast) = homeAndForecastCob(listOf(meal(ageMin = 60, carbs = 50.0, fat = null, protein = null)))
        assertEquals(forecast, home, TOLERANCE)
        assertEquals(MealSpeedClass.FAST, contexts.single().meals.single().speedClass)
    }

    @Test
    fun aFailedSnapshotIsFailedForBothValues() = runBlocking {
        val failing = object : InsulinRangeReadRepository {
            override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> =
                flow { error("read failed") }
        }
        val state = HomeIobSource(
            snapshots = ModelSnapshotService(failing, ShellFakeMealRepository(), IobProfile(), logger, CgmTestIds()),
            changes = flow { },
            clock = clock,
            offsets = ZeroOffsets,
            logger = logger,
            idGenerator = CgmTestIds(),
        ).states(HOUR_MS).first()
        assertEquals(HomeIobState.Failed, state)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR_MS = 3_600_000L
        const val TOLERANCE = 1e-9
        const val FAST_TAU = 60.0
    }
}
