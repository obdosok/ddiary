package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GlucoseForecastEngineContractTest {
    private val engine: GlucoseForecastEngine = StubForecastEngine()

    @Test
    fun equalContextsGiveEqualResults() {
        assertEquals(engine.forecast(context()), engine.forecast(context()))
    }

    @Test
    fun stubGivesFlatLineWithBandAtFiveMinuteSteps() {
        val result = engine.forecast(context(horizonMinutes = 15))
        assertEquals(ForecastHealth.OK, result.health)
        assertEquals(listOf(5L, 10L, 15L).map { NOW_MS + it * MINUTE_MS }, result.points.map { it.timeMs })
        assertTrue(result.points.all { it.mgDl == 120.0 && it.lowMgDl < it.mgDl && it.mgDl < it.highMgDl })
        assertEquals(engine.modelId, result.modelId)
        assertEquals(engine.modelVersion, result.modelVersion)
    }

    @Test
    fun noReadingsGivesInsufficientDataWithoutPoints() {
        val result = engine.forecast(context(readings = emptyList()))
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, result.health)
        assertTrue(result.points.isEmpty())
    }

    @Test
    fun oldReadingGivesStaleWithoutPoints() {
        val result = engine.forecast(context(listOf(ForecastReading(NOW_MS - 21 * MINUTE_MS, 120.0))))
        assertEquals(ForecastHealth.STALE, result.health)
        assertTrue(result.points.isEmpty())
    }

    @Test
    fun resultHasExactlyTheSevenDeclaredComponents() {
        // The result type must stay free of any dose or advice field (ADR 0014 section 2): the constructor call names
        // every component, so adding one breaks the compile and forces a conscious decision.
        val result = ForecastResult(
            points = emptyList(),
            modelId = "m",
            modelVersion = 1,
            parameterVersions = emptyList(),
            health = ForecastHealth.OK,
            lowConfidenceFromMinutes = null,
            basis = ForecastBasis(InsulinCurveOrigin.DEFAULT, null),
        )
        assertEquals(7, componentCount(result::class.java))
        assertEquals(
            listOf(result.points, result.modelId, result.modelVersion, result.parameterVersions, result.health),
            listOf(
                result.component1(), result.component2(), result.component3(), result.component4(),
                result.component5(),
            ),
        )
        assertEquals(null, result.component6())
        assertEquals(ForecastBasis(InsulinCurveOrigin.DEFAULT, null), result.component7())
    }

    @Test
    fun contextHasExactlyTheSevenDeclaredComponents() {
        val c = context()
        assertEquals(7, componentCount(c::class.java))
        assertEquals(NOW_MS, c.component1())
        assertEquals(c.readings, c.component2())
        assertEquals(emptySnapshot, c.component3())
        assertEquals(c.meals, c.component4())
        assertEquals(c.hypotheticalDoses, c.component5())
        assertEquals(60, c.component6())
        assertEquals(c.extras, c.component7())
    }

    private fun componentCount(type: Class<*>) = type.declaredMethods.count { it.name.matches(Regex("component\\d+")) }

    @Test
    fun noPublicMemberNamesAdviceOrDose() {
        val forbidden = listOf("dose", "advice", "recommend", "best")
        val names = listOf(
            ForecastResult::class.java,
            ForecastBasis::class.java,
            ForecastPoint::class.java,
            GlucoseForecastEngine::class.java,
        )
            .flatMap { c -> c.declaredMethods.map { it.name } + c.declaredFields.map { it.name } }
        assertTrue(names.isNotEmpty())
        val offending = names.filter { n -> forbidden.any { n.contains(it, ignoreCase = true) } }
        assertEquals(emptyList(), offending)
    }
}
