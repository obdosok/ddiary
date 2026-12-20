package com.ddiary.forecast

import java.lang.reflect.Modifier
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private class CountingEngine : GlucoseForecastEngine {
    private val inner = StubForecastEngine()
    override val modelId = inner.modelId
    override val modelVersion = inner.modelVersion
    val contexts = mutableListOf<ForecastContext>()

    override fun forecast(context: ForecastContext): ForecastResult {
        contexts += context
        return inner.forecast(context)
    }
}

class WhatIfSimulationTest {
    private val baseline = BaselineForecastEngine()
    private val whatIf = WhatIfSimulation(baseline)

    @Test
    fun initialUnitsAreZero() {
        assertEquals(0.0, WhatIfSimulation.INITIAL_UNITS)
    }

    @Test
    fun onlySimulateIsPublicAndNothingSuggestsASearch() {
        val methods = WhatIfSimulation::class.java.declaredMethods.filter { Modifier.isPublic(it.modifiers) }
        assertEquals(listOf("simulate"), methods.map { it.name })
        val forbidden = listOf("best", "optimal", "recommend", "target", "search", "find", "suggest", "solve")
        WhatIfSimulation::class.java.declaredMethods.forEach { method ->
            forbidden.forEach { word -> assertTrue(!method.name.lowercase().contains(word), method.name) }
        }
    }

    @Test
    fun resultIsTheLiveResultType() {
        val result: ForecastResult = whatIf.simulate(baselineContext(), 1.0, "novorapid")
        assertEquals(ForecastHealth.OK, result.health)
    }

    @Test
    fun zeroUnitsEqualsTheLiveForecastAndAddsNoDose() {
        val counting = CountingEngine()
        val context = baselineContext()
        assertEquals(counting.forecast(context), WhatIfSimulation(counting).simulate(context, 0.0, "novorapid"))
        assertTrue(counting.contexts.all { it.hypotheticalDoses.isEmpty() })
        assertEquals(baseline.forecast(context), whatIf.simulate(context, 0.0, "novorapid"))
    }

    @Test
    fun callsTheEngineExactlyOncePerSimulate() {
        val counting = CountingEngine()
        val simulation = WhatIfSimulation(counting)
        simulation.simulate(baselineContext(), 3.0, "novorapid")
        assertEquals(1, counting.contexts.size)
        simulation.simulate(baselineContext(), 0.0, "novorapid")
        assertEquals(2, counting.contexts.size)
    }

    @Test
    fun passesOneDoseAtNowToTheEngine() {
        val counting = CountingEngine()
        WhatIfSimulation(counting).simulate(baselineContext(), 4.5, "novorapid")
        assertEquals(listOf(HypotheticalDose(NOW_MS, 4.5, "novorapid")), counting.contexts.single().hypotheticalDoses)
    }

    @Test
    fun boundsAreInclusiveAndOutsideValuesAreRejected() {
        whatIf.simulate(baselineContext(), 0.0, "novorapid")
        whatIf.simulate(baselineContext(), 10.0, "novorapid")
        listOf(-0.0001, 10.0001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).forEach {
            assertFailsWith<IllegalArgumentException>("$it") { whatIf.simulate(baselineContext(), it, "novorapid") }
        }
    }

    @Test
    fun blankInsulinIdAndPreexistingHypotheticalDosesAreRejected() {
        assertFailsWith<IllegalArgumentException> { whatIf.simulate(baselineContext(), 1.0, " ") }
        val withDose = baselineContext(hypotheticalDoses = listOf(HypotheticalDose(NOW_MS, 1.0, "novorapid")))
        assertFailsWith<IllegalArgumentException> { whatIf.simulate(withDose, 1.0, "novorapid") }
    }

    @Test
    fun moreInsulinNeverRaisesTheCurveAndLowersItAtTwoHours() {
        val live = whatIf.simulate(baselineContext(), 0.0, "novorapid")
        listOf(1.0, 5.0, 10.0).forEach { units ->
            val simulated = whatIf.simulate(baselineContext(), units, "novorapid")
            live.points.zip(simulated.points).forEach { (zero, with) -> assertTrue(with.mgDl <= zero.mgDl + 1e-9) }
            assertTrue(simulated.points[24].mgDl < live.points[24].mgDl)
        }
    }
}
