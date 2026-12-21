package com.ddiary.forecast.cli

import com.ddiary.forecast.BacktestCase
import com.ddiary.forecast.BandTable
import com.ddiary.forecast.BaselineForecastEngine
import com.ddiary.forecast.ChronologicalSplit
import com.ddiary.forecast.ForecastBacktest
import com.ddiary.forecast.ForecastReading
import com.ddiary.forecast.GlucoseForecastEngine
import com.ddiary.forecast.PredictiveLowBacktest
import com.ddiary.forecast.fromBacktest
import com.ddiary.model.ModelVersion

private const val MS_PER_DAY = 24.0 * 60 * 60_000.0

/** Fewest samples of a horizon for the personal band; the harness default of `BandTable.fromBacktest`. */
private const val BAND_MIN_SAMPLES = 30

/** Splits the cases, judges the baseline engine on the test set and the personal band out of sample. */
class BacktestRunner(private val printer: ReportPrinter) {
    fun run(readings: List<ForecastReading>, built: BuiltCases, settings: RunSettings, model: ManualModel) {
        printer.header(model)
        val split = ChronologicalSplit.testLast(built.cases, settings.testDays)
        printer.counts(built, split.train.size, split.test.size, daysOf(split.train), daysOf(split.test))
        val testReadings = split.test.firstOrNull()
            ?.let { first -> readings.filter { it.timeMs >= first.context.nowMs } }.orEmpty()
        printer.section("Test set, population band")
        judge(BaselineForecastEngine(), split.test, testReadings, settings.lowMgDl)
        val trainReport = ForecastBacktest.run(BaselineForecastEngine(), split.train)
        val table = BandTable.fromBacktest(trainReport, ModelVersion("band-personal", 1), BAND_MIN_SAMPLES)
        printer.section("Personal band from the train set")
        printer.bandTable(table, BAND_MIN_SAMPLES)
        if (table != null) {
            printer.section("Test set, personal band (out of sample)")
            judge(BaselineForecastEngine(table), split.test, testReadings, settings.lowMgDl)
        }
    }

    private fun judge(
        engine: GlucoseForecastEngine,
        test: List<BacktestCase>,
        readings: List<ForecastReading>,
        lowMgDl: Double,
    ) {
        printer.errors(ForecastBacktest.run(engine, test))
        printer.line("Predictive low, bound ${lowMgDl.toInt()} mg/dL")
        printer.predictiveLow(PredictiveLowBacktest.run(engine, test, readings, lowMgDl))
    }

    private fun daysOf(cases: List<BacktestCase>): Double =
        if (cases.size < 2) 0.0 else (cases.last().context.nowMs - cases.first().context.nowMs) / MS_PER_DAY
}
