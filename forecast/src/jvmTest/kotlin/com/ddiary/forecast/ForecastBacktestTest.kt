package com.ddiary.forecast

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DAY_MS = 24 * 60 * MINUTE_MS
private const val EPS = 1e-9

private val allHorizons = listOf(30, 60, 90, 120, 150, 180, 210, 240)

class ForecastBacktestTest {
    @Test
    fun errorsAreExactForConstantEngine() {
        val cases = listOf(
            backtestCase(currentMgDl = 100.0, actual = mapOf(30 to 110.0, 60 to 130.0)),
            backtestCase(currentMgDl = 100.0, actual = mapOf(30 to 90.0, 60 to 70.0)),
        )
        val report = ForecastBacktest.run(ConstantEngine(100.0), cases)
        val at30 = report.stats(BacktestGroup.ALL, 30)!!
        assertEquals(2, at30.engine.n)
        assertEquals(-8.0, at30.engine.p10, EPS)
        assertEquals(0.0, at30.engine.bias, EPS)
        assertEquals(10.0, at30.engine.mae, EPS)
        assertEquals(10.0, at30.engine.rmse, EPS)
        val at60 = report.stats(BacktestGroup.ALL, 60)!!
        assertEquals(0.0, at60.engine.bias, EPS)
        assertEquals(30.0, at60.engine.mae, EPS)
        assertNull(report.stats(BacktestGroup.ALL, 90))
        assertEquals(2, report.evaluated)
        assertEquals(0, report.skipped)
    }

    @Test
    fun bandCoverageIsTheShareOfActualsBetweenTheBandEdges() {
        val cases = listOf(
            backtestCase(actual = mapOf(30 to 100.5)),
            backtestCase(actual = mapOf(30 to 105.0)),
            backtestCase(actual = mapOf(30 to 99.0)),
            backtestCase(actual = mapOf(30 to 98.9)),
        )
        val stats = ForecastBacktest.run(ConstantEngine(100.0), cases).stats(BacktestGroup.ALL, 30)!!
        assertEquals(0.5, stats.bandCoverage!!, EPS)
    }

    @Test
    fun biasIsPredictedMinusActual() {
        val report = ForecastBacktest.run(ConstantEngine(120.0), listOf(backtestCase(actual = mapOf(30 to 100.0))))
        assertEquals(20.0, report.stats(BacktestGroup.ALL, 30)!!.engine.bias, EPS)
    }

    @Test
    fun baselineRepeatsTheNewestReadingOnARamp() {
        val cases = listOf(
            backtestCase(currentMgDl = 100.0, actual = mapOf(30 to 130.0, 60 to 160.0, 90 to 190.0)),
        )
        val report = ForecastBacktest.run(ConstantEngine(100.0), cases)
        for ((horizon, error) in listOf(30 to -30.0, 60 to -60.0, 90 to -90.0)) {
            val stats = report.stats(BacktestGroup.ALL, horizon)!!
            assertEquals(error, stats.baseline.bias, EPS)
            assertEquals(error, stats.engine.bias, EPS)
            assertTrue(!stats.betterThanBaseline)
        }
        val better = ForecastBacktest.run(ConstantEngine(150.0), cases).stats(BacktestGroup.ALL, 60)!!
        assertTrue(better.betterThanBaseline)
    }

    @Test
    fun nearestReadingWithinFiveMinutesIsUsed() {
        val inside = backtestCase(actual = mapOf(35 to 110.0))
        val outside = BacktestCase(
            backtestCase().context,
            listOf(ForecastReading(NOW_MS + 35 * MINUTE_MS + 1, 110.0)),
        )
        val engine = ConstantEngine(100.0)
        assertEquals(1, ForecastBacktest.run(engine, listOf(inside)).stats(BacktestGroup.ALL, 30)!!.engine.n)
        assertNull(ForecastBacktest.run(engine, listOf(outside)).stats(BacktestGroup.ALL, 30))
    }

    @Test
    fun theNearerOfTwoReadingsWins() {
        val case = backtestCase(actual = mapOf(28 to 90.0, 33 to 150.0))
        val stats = ForecastBacktest.run(ConstantEngine(100.0), listOf(case)).stats(BacktestGroup.ALL, 30)!!
        assertEquals(10.0, stats.engine.bias, EPS)
    }

    @Test
    fun notOkResultsAreSkipped() {
        val cases = listOf(backtestCase(actual = mapOf(30 to 100.0)), backtestCase(actual = mapOf(30 to 100.0)))
        val report = ForecastBacktest.run(ConstantEngine(100.0, ForecastHealth.STALE), cases)
        assertEquals(2, report.skipped)
        assertEquals(0, report.evaluated)
        assertTrue(report.byGroup.getValue(BacktestGroup.ALL).isEmpty())
    }

    @Test
    fun groupsFollowTheMealClassInTheLastFourHours() {
        val slow = ForecastMeal(NOW_MS - 3 * 60 * MINUTE_MS, 50.0, MealSpeedClass.SLOW)
        val fast = ForecastMeal(NOW_MS - 30 * MINUTE_MS, 50.0, MealSpeedClass.FAST)
        val old = ForecastMeal(NOW_MS - 4 * 60 * MINUTE_MS - 1, 50.0, MealSpeedClass.SLOW)
        val actual = mapOf(30 to 100.0)
        val cases = listOf(
            backtestCase(actual = actual, meals = listOf(slow, fast)),
            backtestCase(actual = actual, meals = listOf(fast)),
            backtestCase(actual = actual, meals = listOf(old)),
        )
        val report = ForecastBacktest.run(ConstantEngine(100.0), cases)
        assertEquals(3, report.stats(BacktestGroup.ALL, 30)!!.engine.n)
        assertEquals(1, report.stats(BacktestGroup.SLOW, 30)!!.engine.n)
        assertEquals(1, report.stats(BacktestGroup.FAST, 30)!!.engine.n)
        assertEquals(1, report.stats(BacktestGroup.NO_MEAL, 30)!!.engine.n)
    }

    @Test
    fun percentilesInterpolateLinearly() {
        val errors = (1..11).map { it * 10.0 }
        val stats = ErrorStats.of(errors)
        assertEquals(20.0, stats.p10, EPS)
        assertEquals(100.0, stats.p90, EPS)
        assertEquals(11.0, ErrorStats.of(listOf(10.0, 20.0)).p10, EPS)
        assertEquals(19.0, ErrorStats.of(listOf(20.0, 10.0)).p90, EPS)
        assertEquals(5.0, ErrorStats.of(listOf(5.0)).p90, EPS)
    }

    @Test
    fun runIsDeterministic() {
        val cases = listOf(backtestCase(actual = allHorizons.associateWith { 100.0 + it }))
        val engine = ConstantEngine(90.0)
        assertEquals(ForecastBacktest.run(engine, cases), ForecastBacktest.run(engine, cases))
    }

    @Test
    fun caseRejectsLeaksAndAcceptsTheBoundary() {
        val ctx = backtestCase().context
        BacktestCase(ctx, emptyList())
        assertFailsWith<IllegalArgumentException> { BacktestCase(ctx, listOf(ForecastReading(NOW_MS, 100.0))) }
        BacktestCase(ctx, listOf(ForecastReading(NOW_MS + 1, 100.0)))
        val future = ForecastContext(NOW_MS, listOf(ForecastReading(NOW_MS + 1, 100.0)), emptySnapshot, emptyList())
        assertFailsWith<IllegalArgumentException> { BacktestCase(future, emptyList()) }
        val atNow = ForecastContext(NOW_MS, listOf(ForecastReading(NOW_MS, 100.0)), emptySnapshot, emptyList())
        BacktestCase(atNow, emptyList())
        assertFailsWith<IllegalArgumentException> {
            BacktestCase(ctx, listOf(ForecastReading(NOW_MS + 2, 1.0), ForecastReading(NOW_MS + 1, 1.0)))
        }
    }

    @Test
    fun splitNeverLeaksOverShuffledInput() {
        val random = Random(7)
        repeat(20) {
            val times = List(40) { NOW_MS + random.nextLong(0, 10 * DAY_MS) }
            val cases = times.map { backtestCase(nowMs = it) }.shuffled(random)
            val split = ChronologicalSplit.testLast(cases, testDays = 3)
            assertEquals(cases.size, split.train.size + split.test.size)
            val newestTrain = split.train.maxOfOrNull { it.context.nowMs } ?: Long.MIN_VALUE
            assertTrue(split.test.all { it.context.nowMs >= newestTrain })
            assertTrue(split.test.all { it.context.nowMs > split.test.maxOf { c -> c.context.nowMs } - 3 * DAY_MS })
            assertEquals(split.train.map { it.context.nowMs }.sorted(), split.train.map { it.context.nowMs })
        }
    }

    @Test
    fun splitBoundaryAndValidation() {
        val cases = listOf(0L, 1L, 2L, 3L).map { backtestCase(nowMs = NOW_MS + it * DAY_MS) }
        val split = ChronologicalSplit.testLast(cases, testDays = 2)
        assertEquals(listOf(NOW_MS + 2 * DAY_MS, NOW_MS + 3 * DAY_MS), split.test.map { it.context.nowMs })
        assertEquals(2, split.train.size)
        assertFailsWith<IllegalArgumentException> { ChronologicalSplit.testLast(cases, 0) }
        assertEquals(ChronologicalSplit.Split(emptyList(), emptyList()), ChronologicalSplit.testLast(emptyList(), 1))
    }
}
