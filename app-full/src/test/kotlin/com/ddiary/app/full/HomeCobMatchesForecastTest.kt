package com.ddiary.app.full

import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.DataChange
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.forecast.ForecastBasis
import com.ddiary.forecast.ForecastContext
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.GlucoseForecastEngine
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.model.ModelSnapshotService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

/** Home COB and the forecast read one `CarbAppearance`: the snapshot's (T08.36, spec 0011 Behavior 11). */
class HomeCobMatchesForecastTest {
    private val clock = CgmTestClock()
    private val logger = object : Logger {
        override fun log(record: LogRecord) = Unit
    }

    private object NoProfile : ModelProfileRepository {
        override fun observe(): Flow<ModelProfile> = flowOf(ModelProfile(null, null, null, null))

        override suspend fun setBodyWeight(kg: Double?) = Unit

        override suspend fun setManualIsf(mgDlPerU: Double?) = Unit

        override suspend fun setManualCarbFactor(mgDlPerG: Double?) = Unit

        override suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?) = Unit

        override suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?) = Unit

        override suspend fun setManualSolidLagMinutes(minutes: Double?) = Unit

        override fun observeManualTimings(): Flow<List<ManualInsulinTiming>> = flowOf(emptyList())

        override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) = Unit

        override suspend fun clearManualTiming(insulinId: String) = Unit
    }

    private object NoInsulin : InsulinRangeReadRepository {
        override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> =
            flowOf(emptyList())
    }

    private fun component(carbs: Double, fat: Double, texture: MealTexture?, sugarsShare: Double?) = MealComponent(
        name = "component",
        naturalUnit = NaturalUnit.PORTION,
        unitCount = 1.0,
        macrosPerUnit = Macronutrients(carbs, proteinGrams = 0.0, fatGrams = fat),
        texture = texture,
        sugarsShare = sugarsShare,
    )

    private fun reading(minutesAgo: Long, meal: MealRecord) = MealReading(
        id = "m$minutesAgo",
        meal = meal,
        eventTime = EventTime(clock.nowMs - minutesAgo * 60_000L, 0),
        externalId = null,
        updatedAtMs = clock.nowMs,
    )

    @Test
    fun homeCobEqualsTheForecastsCobForTheSameMeals() = runBlocking {
        val repository = ShellFakeMealRepository()
        val beer = component(20.0, 0.0, MealTexture.LIQUID, 0.05)
        val nuts = component(6.0, 25.0, MealTexture.SOLID, null)
        val beerWithNuts = MealRecord(text = "beer with nuts", components = listOf(beer, nuts))
        val totalsOnly = MealRecord(
            text = "imported",
            components = emptyList(),
            reportedCarbsGrams = 45.0,
            reportedFatGrams = 12.0,
        )
        repository.insertManual(reading(minutesAgo = 90, meal = beerWithNuts))
        repository.insertManual(reading(minutesAgo = 30, meal = totalsOnly))
        val snapshots = ModelSnapshotService(NoInsulin, repository, noGlucoseRead, NoProfile, logger, CgmTestIds())
        val contexts = mutableListOf<ForecastContext>()
        val provider = ForecastProvider(
            changes = MutableSharedFlow<DataChange>(),
            sources = ForecastSources(
                readingsBetween = { _, _ -> flowOf(emptyList()) },
                snapshotAt = snapshots::snapshotAt,
            ),
            engine = capturing(contexts),
            clock = clock,
            failures = AlertFailureLog(logger, clock, object : IdGenerator {
                override fun nextId() = "trace"
            }),
        )
        provider.run()
        val forecast = contexts.single().snapshot
        val home = snapshots.snapshotAt(clock.nowMs, 0)
        assertTrue(home.cobGrams > 0.0)
        assertEquals(home.cobGrams, forecast.cobGrams)
        assertEquals(forecast.carbAppearance.onBoardAt(clock.nowMs), forecast.cobGrams)
        assertEquals(home.mealTimings, forecast.mealTimings)
        listOf(0L, 15L, 45L, 90L, 180L).forEach {
            val timeMs = clock.nowMs + it * 60_000L
            assertEquals(home.carbAppearance.rateAt(timeMs), forecast.carbAppearance.rateAt(timeMs))
            assertEquals(home.carbAppearance.onBoardAt(timeMs), forecast.carbAppearance.onBoardAt(timeMs))
        }
    }

    private fun capturing(contexts: MutableList<ForecastContext>) = object : GlucoseForecastEngine {
        override val modelId = "capturing"
        override val modelVersion = 1

        override fun forecast(context: ForecastContext): ForecastResult {
            contexts += context
            val basis = ForecastBasis(InsulinCurveOrigin.DEFAULT, null)
            return ForecastResult(emptyList(), modelId, modelVersion, emptyList(), ForecastHealth.OK, null, basis)
        }
    }
}
