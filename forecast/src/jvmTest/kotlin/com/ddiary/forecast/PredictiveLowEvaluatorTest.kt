package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val BOUND = 70.0
private const val SECOND_MS = 1_000L

/** Central curve flat at 100 mg/dL, then at the bound from [crossAtMinutes] and falling one mg/dL per minute after. */
private fun curve(crossAtMinutes: Int?, nowMs: Long = NOW_MS, horizon: Int = 60): ForecastResult {
    val points = (0..horizon step 5).map { minutes ->
        val crossed = crossAtMinutes != null && minutes >= crossAtMinutes
        val mgDl = if (crossed) BOUND - (minutes - requireNotNull(crossAtMinutes)) else 100.0
        point(nowMs + minutes * MINUTE_MS, mgDl)
    }
    return result(points, ForecastHealth.OK)
}

private fun input(
    result: ForecastResult = curve(15),
    current: Double = 100.0,
    nowMs: Long = NOW_MS,
    episode: Boolean = false,
    hour: Int = 12,
) = PredictiveLowInput(result, current, BOUND, nowMs, episode, hour)

class PredictiveLowEvaluatorTest {
    private fun evaluate(input: PredictiveLowInput, state: PredictiveLowState = PredictiveLowState.INITIAL) =
        PredictiveLowEvaluator.evaluate(input, state)

    /** Two hits five minutes apart; returns the second outcome. */
    private fun twoHits(first: PredictiveLowInput, second: PredictiveLowInput): PredictiveLowOutcome =
        evaluate(second, evaluate(first).state)

    private fun at(minutes: Long, block: (Long) -> PredictiveLowInput) = block(NOW_MS + minutes * MINUTE_MS)

    @Test
    fun aFirstHitOnlyRecordsItself() {
        val outcome = evaluate(input())
        assertNull(outcome.alert)
        assertEquals(PredictiveLowState(lastHitMs = NOW_MS), outcome.state)
    }

    @Test
    fun secondHitFiveAndTenMinutesLaterFiresAndMutes() {
        listOf(5L, 10L).forEach { gap ->
            val second = at(gap) { input(curve(15, it), nowMs = it) }
            val outcome = twoHits(input(), second)
            assertNotNull(outcome.alert, "gap $gap")
            assertEquals(PredictiveLowState(null, second.nowMs + 30 * MINUTE_MS), outcome.state)
        }
    }

    @Test
    fun secondHitTooLateTooEarlyOrSimultaneousDoesNotFire() {
        listOf(10 * MINUTE_MS + 1, 0L).forEach { gapMs ->
            val second = input(curve(15, NOW_MS + gapMs), nowMs = NOW_MS + gapMs)
            val outcome = twoHits(input(), second)
            assertNull(outcome.alert, "gap $gapMs")
            assertEquals(second.nowMs, outcome.state.lastHitMs)
        }
    }

    @Test
    fun aNonHitInBetweenResetsTheFirstHit() {
        val reset = evaluate(input(curve(null)), evaluate(input()).state)
        assertEquals(PredictiveLowState.INITIAL, reset.state)
        val second = at(5) { input(curve(15, it), nowMs = it) }
        assertNull(evaluate(second, reset.state).alert)
    }

    @Test
    fun theMuteHoldsUntilThirtyMinutesAndThenEvaluationIsAllowedAgain() {
        val muted = twoHits(input(), at(5) { input(curve(15, it), nowMs = it) }).state
        val mutedUntil = checkNotNull(muted.mutedUntilMs)
        val justBefore = input(curve(15, mutedUntil - SECOND_MS), nowMs = mutedUntil - SECOND_MS)
        val before = evaluate(justBefore, muted)
        assertNull(before.alert)
        assertNull(before.state.lastHitMs)
        assertEquals(mutedUntil, before.state.mutedUntilMs)
        val atEnd = evaluate(input(curve(15, mutedUntil), nowMs = mutedUntil), muted)
        assertNull(atEnd.alert)
        assertEquals(mutedUntil, atEnd.state.lastHitMs)
        val again = input(curve(15, mutedUntil + 5 * MINUTE_MS), nowMs = mutedUntil + 5 * MINUTE_MS)
        assertNotNull(evaluate(again, atEnd.state).alert)
    }

    @Test
    fun eachHitConditionOnItsOwnStopsTheAlert() {
        val second = { block: (Long) -> PredictiveLowInput -> at(5, block) }
        val stale = result(emptyList(), ForecastHealth.STALE)
        val variants = listOf<(Long) -> PredictiveLowInput>(
            { input(stale, nowMs = it) },
            { input(result(emptyList(), ForecastHealth.INSUFFICIENT_DATA), nowMs = it) },
            { input(current = 70.0, nowMs = it) },
            { input(current = 141.0, nowMs = it) },
            { input(curve(25, it), nowMs = it) },
            { input(curve(null, it), nowMs = it) },
            { input(curve(15, it), nowMs = it, episode = true) },
        )
        variants.forEachIndexed { index, variant ->
            assertNull(twoHits(input(), second(variant)).alert, "variant $index")
        }
        val muted = PredictiveLowState(lastHitMs = NOW_MS, mutedUntilMs = NOW_MS + 60 * MINUTE_MS)
        val outcome = evaluate(second { input(curve(15, it), nowMs = it) }, muted)
        assertNull(outcome.alert)
        assertNull(outcome.state.lastHitMs)
        val withEpisode = evaluate(second { input(curve(15, it), nowMs = it, episode = true) }, evaluate(input()).state)
        assertNull(withEpisode.state.lastHitMs)
    }

    @Test
    fun theAllConditionsBaselineFires() {
        assertNotNull(twoHits(input(), at(5) { input(curve(15, it), nowMs = it) }).alert)
    }

    @Test
    fun proximityGateIsExclusiveAtTheBoundAndInclusiveAtSeventyAbove() {
        fun fires(current: Double) =
            twoHits(input(current = current), at(5) { input(curve(15, it), current, it) }).alert != null
        assertEquals(true, fires(140.0))
        assertEquals(false, fires(140.1))
        assertEquals(false, fires(70.0))
        assertEquals(false, fires(69.9))
        assertEquals(true, fires(70.1))
    }

    @Test
    fun theCrossingAtTwentyMinutesCountsAndAtTwentyFiveDoesNot() {
        assertNotNull(twoHits(input(curve(20)), at(5) { input(curve(20, it), nowMs = it) }).alert)
        assertNull(twoHits(input(curve(25)), at(5) { input(curve(25, it), nowMs = it) }).alert)
    }

    @Test
    fun theAlertCarriesTheFirstCrossingPoint() {
        val second = at(5) { input(curve(10, it), nowMs = it) }
        val alert = assertNotNull(twoHits(input(curve(10)), second).alert)
        assertEquals(10, alert.minutesToCrossing)
        assertEquals(BOUND, alert.forecastMgDl)
    }

    @Test
    fun gentleIsTrueOnlyForTheNightHours() {
        listOf(0 to true, 6 to true, 7 to false, 23 to false).forEach { (hour, gentle) ->
            val second = at(5) { input(curve(15, it), nowMs = it, hour = hour) }
            assertEquals(gentle, assertNotNull(twoHits(input(hour = hour), second).alert).gentle, "hour $hour")
        }
    }

    @Test
    fun inputRejectsAnInvalidLocalHourAndNonFiniteValues() {
        listOf(-1, 24).forEach { kotlin.test.assertFailsWith<IllegalArgumentException> { input(hour = it) } }
        kotlin.test.assertFailsWith<IllegalArgumentException> { input(current = Double.NaN) }
    }

    /** Falls 2 mg/dL per minute from 200 to 120, 1 per minute to 76, then creeps down 0.1 per minute above 70. */
    private fun creepingFall(minutes: Int): Double = when {
        minutes <= 40 -> 200.0 - 2 * minutes
        minutes <= 84 -> 120.0 - (minutes - 40)
        else -> 76.0 - 0.1 * (minutes - 84)
    }

    @Test
    fun replayOverAFallThatCreepsTowardTheBoundGivesOneAlertInsideTheMute() {
        val engine = BaselineForecastEngine()
        var state = PredictiveLowState.INITIAL
        val alertsAt = mutableListOf<Int>()
        val hitsIfUnmuted = mutableListOf<Int>()
        for (k in 0..105 step 5) {
            val now = NOW_MS + k * MINUTE_MS
            val readings = (maxOf(0, k - 60)..k step 5).map {
                ForecastReading(NOW_MS + it * MINUTE_MS, creepingFall(it))
            }
            val current = creepingFall(k)
            val forecast = engine.forecast(ForecastContext(now, readings, baselineSnapshot()))
            val live = PredictiveLowInput(forecast, current, BOUND, now, current <= BOUND, 12)
            val outcome = PredictiveLowEvaluator.evaluate(live, state)
            if (outcome.alert != null) alertsAt += k
            val probe = PredictiveLowEvaluator.evaluate(live, PredictiveLowState(lastHitMs = now - 5 * MINUTE_MS))
            if (probe.alert != null) hitsIfUnmuted += k
            state = outcome.state
        }
        assertEquals(1, alertsAt.size, "alerts at $alertsAt")
        val muteEnd = alertsAt.single() + 30
        assertEquals(true, hitsIfUnmuted.count { it > alertsAt.single() && it < muteEnd } >= 2, "hits $hitsIfUnmuted")
        assertEquals(true, creepingFall(105) > BOUND)
    }
}
