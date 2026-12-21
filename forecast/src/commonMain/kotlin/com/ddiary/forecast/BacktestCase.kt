package com.ddiary.forecast

/**
 * One replay point: the [context] an engine sees at its origin and the readings that really followed ([actual],
 * oldest first). The no-leak rule is checked here: the context holds nothing after its origin and [actual] nothing
 * at or before it (docs/specs/0012-forecast.md rule 10).
 */
data class BacktestCase(val context: ForecastContext, val actual: List<ForecastReading>) {
    init {
        require(context.readings.all { it.timeMs <= context.nowMs }) { "context readings must not be after nowMs" }
        require(actual.all { it.timeMs > context.nowMs }) { "actual readings must be after nowMs" }
        require(actual.zipWithNext().all { (a, b) -> a.timeMs <= b.timeMs }) { "actual must be oldest first" }
    }
}
