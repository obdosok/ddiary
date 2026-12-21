package com.ddiary.forecast

private const val STEP_MS = 5 * 60_000L
private const val STALE_AFTER_MS = 20 * 60_000L
private const val STUB_BAND_MG_DL = 20.0

/** Flat line at the last reading with a fixed band. */
class StubForecastEngine : GlucoseForecastEngine {
    override val modelId = "stub-flat"
    override val modelVersion = 1

    override fun forecast(context: ForecastContext): ForecastResult {
        val last = context.readings.lastOrNull()
        val fresh = last != null && context.nowMs - last.timeMs <= STALE_AFTER_MS
        return when {
            last == null -> result(ForecastHealth.INSUFFICIENT_DATA, emptyList())
            !fresh -> result(ForecastHealth.STALE, emptyList())
            else -> result(ForecastHealth.OK, flatLine(context, last.mgDl))
        }
    }

    private fun flatLine(context: ForecastContext, mgDl: Double) = (1..context.horizonMinutes / 5).map {
        ForecastPoint(context.nowMs + it * STEP_MS, mgDl, mgDl - STUB_BAND_MG_DL, mgDl + STUB_BAND_MG_DL)
    }

    private fun result(health: ForecastHealth, points: List<ForecastPoint>) =
        ForecastResult(points, modelId, modelVersion, emptyList(), health, 120, NO_BASIS)
}
