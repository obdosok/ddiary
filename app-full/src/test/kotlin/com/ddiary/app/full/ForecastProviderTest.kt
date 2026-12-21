package com.ddiary.app.full

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.LogRecord
import com.ddiary.common.Logger
import com.ddiary.diary.DataChange
import com.ddiary.diary.GlucoseReading
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.glucose.GlucosePlausibilityStatus
import com.ddiary.domain.glucose.GlucoseValue
import com.ddiary.domain.meal.MealRecord
import com.ddiary.forecast.BaselineForecastEngine
import com.ddiary.forecast.ForecastBasis
import com.ddiary.forecast.ForecastContext
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.HypotheticalDose
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.GlucoseForecastEngine
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.forecast.MealSpeedClass
import com.ddiary.model.ModelParameterSet
import com.ddiary.model.ModelSnapshot
import com.ddiary.model.ModelSnapshotException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class ForecastProviderTest {
    private val changes = MutableSharedFlow<DataChange>()
    private val modelChanges = MutableSharedFlow<Unit>()
    private val logged = mutableListOf<LogRecord>()
    private val runs = AtomicInteger()
    private val contexts = mutableListOf<ForecastContext>()
    private var gate: CountDownLatch? = null
    private var engineFailure: Throwable? = null
    private var snapshotFailure: Throwable? = null
    private var readings = listOf(reading(ageMin = 2, mgDl = 142.0))
    private var meals = emptyList<MealReading>()
    private val scope = CoroutineScope(Dispatchers.Default + Job())

    private val countingEngine = object : GlucoseForecastEngine {
        override val modelId = "counting"
        override val modelVersion = 1

        override fun forecast(context: ForecastContext): ForecastResult {
            runs.incrementAndGet()
            synchronized(contexts) { contexts += context }
            gate?.await()
            engineFailure?.let { throw it }
            return ForecastResult(emptyList(), modelId, modelVersion, emptyList(), ForecastHealth.OK, null, BASIS)
        }
    }

    private fun provider(engine: GlucoseForecastEngine = countingEngine) = ForecastProvider(
        changes = changes,
        sources = ForecastSources(
            readingsBetween = { _, _ -> flowOf(readings) },
            mealsBetween = { _, _ -> flowOf(meals) },
            snapshotAt = { _, _ -> snapshotFailure?.let { throw it } ?: snapshot() },
        ),
        engine = engine,
        clock = clock,
        failures = AlertFailureLog(
            logger = object : Logger {
                override fun log(record: LogRecord) {
                    synchronized(logged) { logged += record }
                }
            },
            clock = clock,
            ids = object : IdGenerator {
                override fun nextId() = "trace-1"
            },
        ),
        modelChanges = modelChanges,
    )

    private suspend fun started(provider: ForecastProvider): ForecastProvider {
        provider.onStart(scope)
        awaitRuns(1)
        withTimeout(TIMEOUT_MS) {
            changes.subscriptionCount.first { it == 1 }
            modelChanges.subscriptionCount.first { it == 1 }
        }
        return provider
    }

    private suspend fun awaitRuns(count: Int) = withTimeout(TIMEOUT_MS) {
        while (runs.get() < count) delay(POLL_MS)
    }

    @Test
    fun oneChangeTriggersExactlyOneRun() = runBlocking {
        started(provider())
        changes.emit(DataChange.GLUCOSE)
        awaitRuns(2)
        delay(SETTLE_MS)
        assertEquals(2, runs.get())
        scope.cancel()
    }

    @Test
    fun aModelProfileChangeTriggersARunWithoutARestart() = runBlocking {
        started(provider())
        modelChanges.emit(Unit)
        awaitRuns(2)
        delay(SETTLE_MS)
        assertEquals(2, runs.get())
        scope.cancel()
    }

    @Test
    fun settingsChangesDoNotTriggerARun() = runBlocking {
        started(provider())
        changes.emit(DataChange.SETTINGS)
        delay(SETTLE_MS)
        assertEquals(1, runs.get())
        scope.cancel()
    }

    @Test
    fun aBurstDuringARunRunsOnceMoreAndNeverInParallel() = runBlocking {
        started(provider())
        gate = CountDownLatch(1)
        changes.emit(DataChange.MEAL)
        awaitRuns(2)
        repeat(BURST) { changes.emit(DataChange.INSULIN) }
        gate?.countDown()
        // Wait for the follow-up run rather than sampling one moment: on a loaded CI runner it can
        // start later than any fixed settle time. The settle then only checks that no extra run follows.
        awaitRuns(3)
        delay(SETTLE_MS)
        assertEquals(3, runs.get())
        scope.cancel()
    }

    @Test
    fun aTickRunsAndFailedTicksNeverStopTheJob() = runBlocking {
        val provider = started(provider())
        engineFailure = IllegalStateException("boom")
        provider.onTick()
        awaitRuns(2)
        engineFailure = null
        provider.onTick()
        awaitRuns(3)
        scope.cancel()
    }

    @Test
    fun mealsMapToSpeedClassesAndAMealWithoutCarbsIsDropped() = runBlocking {
        meals = listOf(
            meal(ageMin = 30, carbs = 40.0, fat = 5.0, protein = 5.0),
            meal(ageMin = 60, carbs = 40.0, fat = 20.0, protein = 20.0),
            meal(ageMin = 90, carbs = null, fat = 30.0, protein = 30.0),
            meal(ageMin = 120, carbs = 0.0, fat = 30.0, protein = 30.0),
        )
        provider().run()
        val mapped = contexts.single().meals
        assertEquals(listOf(MealSpeedClass.FAST, MealSpeedClass.SLOW), mapped.map { it.speedClass })
        assertEquals(listOf(40.0, 40.0), mapped.map { it.carbsGrams })
        assertEquals(listOf(NOW - 30 * MINUTE, NOW - 60 * MINUTE), mapped.map { it.timeMs })
    }

    @Test
    fun readingsMapOldestFirstWithTheDefaultHorizon() = runBlocking {
        readings = listOf(reading(ageMin = 5, mgDl = 150.0), reading(ageMin = 10, mgDl = 140.0))
        provider().run()
        val context = contexts.single()
        assertEquals(listOf(140.0, 150.0), context.readings.map { it.mgDl })
        assertEquals(NOW, context.nowMs)
        assertEquals(240, context.horizonMinutes)
    }

    @Test
    fun aFailedSnapshotReadGivesNoForecastAndOneLogRecordWithoutValues() = runBlocking {
        val provider = provider()
        provider.run()
        meals = listOf(meal(ageMin = 10, carbs = 55.5, fat = 1.0, protein = 1.0))
        snapshotFailure = ModelSnapshotException(ModelSnapshotException.Reason.DIARY_READ_FAILED)
        provider.run()
        assertEquals(ForecastState.Failed, provider.forecast.value)
        val record = logged.single()
        assertEquals(ForecastProvider.RUN_FAILED, record.eventCode)
        assertEquals("trace-1", record.traceId.value)
        val text = record.toString()
        assertFalse(listOf("142", "55.5").any { it in text })
    }

    @Test
    fun theInitialStateIsLoadingNotFailed() {
        assertEquals(ForecastState.Loading, provider().forecast.value)
    }

    @Test
    fun aFailedRunRecoversOnTheNextSuccessfulRunAndLogsOncePerFailure() = runBlocking {
        val provider = provider()
        snapshotFailure = ModelSnapshotException(ModelSnapshotException.Reason.DIARY_READ_FAILED)
        withTimeout(TIMEOUT_MS) { provider.run() }
        assertEquals(ForecastState.Failed, provider.forecast.value)
        assertEquals(1, logged.size)
        snapshotFailure = null
        withTimeout(TIMEOUT_MS) { provider.run() }
        assertTrue(provider.forecast.value is ForecastState.Ready)
        assertEquals(1, logged.size)
    }

    @Test
    fun anEngineExceptionIsLoggedOnceWithoutItsMessage() = runBlocking {
        engineFailure = IllegalStateException("glucose 142 dose 4.5")
        val provider = provider()
        provider.run()
        assertEquals(ForecastState.Failed, provider.forecast.value)
        val text = logged.single().toString()
        assertFalse(listOf("142", "4.5").any { it in text })
    }

    @Test
    fun aStaleNewestReadingGivesAStaleResult() = runBlocking {
        readings = listOf(reading(ageMin = 25, mgDl = 142.0))
        val provider = provider(BaselineForecastEngine())
        provider.run()
        assertEquals(ForecastHealth.STALE, (provider.forecast.value as ForecastState.Ready).result.health)
        assertTrue(logged.isEmpty())
    }

    @Test
    fun noReadingsGiveAnInsufficientDataResult() = runBlocking {
        readings = emptyList()
        val provider = provider(BaselineForecastEngine())
        provider.run()
        val ready = provider.forecast.value as ForecastState.Ready
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, ready.result.health)
    }

    @Test
    fun cancellationIsRethrownAndNotLogged() = runBlocking {
        snapshotFailure = CancellationException("cancelled")
        val provider = provider()
        assertFailsWith<CancellationException> { provider.run() }
        assertTrue(logged.isEmpty())
    }

    @Test
    fun theWhatIfRunsOverTheLiveContextAndZeroIsTheLiveRun() = runBlocking {
        val provider = provider()
        assertNull(provider.simulate(0.0))
        provider.run()

        provider.simulate(0.0)
        provider.simulate(WHAT_IF_MAX_UNITS)

        val (live, zero, ten) = contexts
        assertEquals(live, zero)
        assertEquals(live, ten.copy(hypotheticalDoses = emptyList()))
        assertEquals(
            listOf(HypotheticalDose(NOW, WHAT_IF_MAX_UNITS, ForecastProvider.DEFAULT_WHAT_IF_INSULIN_ID)),
            ten.hypotheticalDoses,
        )
    }

    @Test
    fun aFailedLiveRunLeavesNoContextToSimulateFrom() = runBlocking {
        val provider = provider()
        provider.run()
        engineFailure = IllegalStateException("boom")
        provider.run()

        assertNull(provider.simulate(1.0))
    }

    @Test
    fun anOutOfRangeAmountIsLoggedAndGivesNothing() = runBlocking {
        val provider = provider()
        provider.run()

        assertNull(provider.simulate(WHAT_IF_MAX_UNITS + 0.5))
        assertEquals(ForecastProvider.WHAT_IF_FAILED, logged.single().eventCode)
    }

    @Test
    fun theSimulatorMapsTheEndsOfTheSliderAndReturnsTheChartState() = runBlocking {
        val provider = provider(pointEngine)
        provider.run()
        val simulator = provider.whatIfSimulator()

        val atZero = simulator.simulate(0.0)
        val atTen = simulator.simulate(WHAT_IF_MAX_UNITS)

        val simulated = contexts.drop(1).map { context -> context.hypotheticalDoses.map { it.units } }
        assertEquals(listOf(emptyList(), listOf(WHAT_IF_MAX_UNITS)), simulated)
        assertEquals(1, atZero?.points?.size)
        assertEquals(1, atTen?.points?.size)
    }

    private val pointEngine = object : GlucoseForecastEngine {
        override val modelId = "points"
        override val modelVersion = 1

        override fun forecast(context: ForecastContext): ForecastResult {
            synchronized(contexts) { contexts += context }
            return ForecastResult(
                listOf(ForecastPoint(NOW, 100.0, 90.0, 110.0)),
                modelId,
                modelVersion,
                emptyList(),
                ForecastHealth.OK,
                null,
                BASIS,
            )
        }
    }

    private fun snapshot() =
        ModelSnapshot(NOW, ModelParameterSet(null, null), { error("unused") }, emptyList(), 0.0, 0.0)

    private fun reading(ageMin: Long, mgDl: Double) = GlucoseReading(
        id = "r$ageMin",
        value = GlucoseValue.fromMgDl(mgDl),
        status = GlucosePlausibilityStatus.OK,
        eventTime = EventTime(NOW - ageMin * MINUTE, utcOffsetSeconds = 0),
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = NOW,
    )

    private fun meal(ageMin: Long, carbs: Double?, fat: Double, protein: Double) = MealReading(
        id = "m$ageMin",
        meal = MealRecord(
            text = "meal",
            components = emptyList(),
            reportedCarbsGrams = carbs,
            reportedProteinGrams = protein,
            reportedFatGrams = fat,
        ),
        eventTime = EventTime(NOW - ageMin * MINUTE, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = NOW,
    )

    private companion object {
        const val NOW = 1_700_000_000_000L
        val BASIS = ForecastBasis(InsulinCurveOrigin.DEFAULT, null)
        const val MINUTE = 60_000L
        const val TIMEOUT_MS = 5_000L
        const val POLL_MS = 5L
        const val SETTLE_MS = 300L
        const val BURST = 5
        const val WHAT_IF_MAX_UNITS = 10.0
        val clock = object : Clock {
            override fun nowUtcEpochMs() = NOW

            override fun currentUtcOffsetSeconds() = 0
        }
    }
}
