package com.ddiary.forecast

/**
 * A versioned glucose forecast model. Plain and non-suspending on purpose: equal contexts give equal results and the
 * engine reads nothing but the context (module spec 0012 rule 1, ADR 0014).
 */
interface GlucoseForecastEngine {
    val modelId: String
    val modelVersion: Int

    fun forecast(context: ForecastContext): ForecastResult
}
