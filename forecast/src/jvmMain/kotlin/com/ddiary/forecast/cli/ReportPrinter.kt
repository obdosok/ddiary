package com.ddiary.forecast.cli

import com.ddiary.forecast.BacktestGroup
import com.ddiary.forecast.BacktestReport
import com.ddiary.forecast.BandTable
import com.ddiary.forecast.HorizonStats
import com.ddiary.forecast.PredictiveLowReport
import java.util.Locale

private const val PERCENT = 100.0

/** Writes aggregates only: counts, error statistics, band anchors and alert metrics, never a row of the input. */
class ReportPrinter(private val out: Appendable) {
    fun line(text: String = "") {
        out.append(text).append('\n')
    }

    fun header(model: ManualModel) {
        line(
            "Model: insulin curve ${model.curveText}, sensitivity ${one(model.isf)}, " +
                "carbohydrate factor ${one(model.carbFactor)}",
        )
    }

    fun counts(built: BuiltCases, train: Int, test: Int, trainDays: Double, testDays: Double) {
        line("Cases: built ${built.cases.size}, skipped origins ${built.skippedOrigins}, train $train, test $test")
        line("Days: train ${one(trainDays)}, test ${one(testDays)}")
    }

    fun section(title: String) {
        line()
        line("== $title")
    }

    fun errors(report: BacktestReport) {
        line("Evaluated ${report.evaluated}, skipped ${report.skipped}")
        for (group in BacktestGroup.entries) {
            line("[${group.name}]")
            report.byGroup[group].orEmpty().forEach { line(horizon(it)) }
        }
    }

    fun bandTable(table: BandTable?, minSamples: Int) {
        if (table == null) {
            line("No personal band: no horizon of the train set has $minSamples samples")
            return
        }
        line("${table.version.modelId} v${table.version.version}")
        table.anchors.forEach { line("  ${it.minutes} min: low ${one(it.lowError)}, high ${one(it.highError)}") }
    }

    fun predictiveLow(report: PredictiveLowReport) {
        val recall = report.recall?.let { one(it * PERCENT) + " %" } ?: "n/a"
        line("Events ${report.events}, detected ${report.detected}, recall $recall")
        line("Alerts ${report.alerts}, false alerts ${report.falseAlerts}, per day ${two(report.falseAlertsPerDay)}")
        line("Meets release gate: ${report.meetsReleaseGate}")
    }

    private fun horizon(stats: HorizonStats): String {
        val e = stats.engine
        val coverage = stats.bandCoverage?.let { one(it * PERCENT) + " %" } ?: "n/a"
        return "  ${stats.horizonMinutes} min: n=${e.n} bias=${one(e.bias)} mae=${one(e.mae)} rmse=${one(e.rmse)} " +
            "p10=${one(e.p10)} p90=${one(e.p90)} baselineRmse=${one(stats.baseline.rmse)} " +
            "betterThanBaseline=${stats.betterThanBaseline} bandCoverage=$coverage"
    }

    private fun one(value: Double) = String.format(Locale.ROOT, "%.1f", value)

    private fun two(value: Double) = String.format(Locale.ROOT, "%.2f", value)
}
