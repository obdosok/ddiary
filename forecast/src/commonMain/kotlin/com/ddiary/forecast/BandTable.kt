package com.ddiary.forecast

import com.ddiary.model.ModelVersion

/** RMSE at 30 minutes, mg/dL. Evidence `hypothesis` (research 0012 Part B); docs/specs/0012-forecast.md rule 6. */
private const val RMSE_30_MG_DL = 20.0

/** RMSE at 60 minutes, mg/dL. Evidence `hypothesis` (research 0012 Part B); docs/specs/0012-forecast.md rule 6. */
private const val RMSE_60_MG_DL = 32.0

/** RMSE at 120 minutes, mg/dL. Evidence `hypothesis` (research 0012 Part B); docs/specs/0012-forecast.md rule 6. */
private const val RMSE_120_MG_DL = 46.0

/**
 * Half-width of an 80 % interval in standard deviations of a normal error. Evidence `research` (the normal quantile);
 * applying it to an RMSE is a `hypothesis`, docs/specs/0012-forecast.md rule 6.
 */
private const val INTERVAL_80_MULTIPLIER = 1.2816

/**
 * Versioned per-horizon error percentiles of an engine (ADR 0014, docs/specs/0012-forecast.md rule 6). Between anchors
 * the errors are linear; beyond the last anchor they continue with the slope of the last segment.
 */
class BandTable(val version: ModelVersion, val anchors: List<BandAnchor>) {
    init {
        require(anchors.isNotEmpty() && anchors.first().minutes == 0) { "anchors must start at minute 0" }
        require(anchors.zipWithNext().all { (a, b) -> a.minutes < b.minutes }) { "anchors must ascend in minutes" }
    }

    fun errorsAt(minutes: Double): BandErrors {
        val after = anchors.indexOfFirst { it.minutes > minutes }
        return when {
            anchors.size == 1 -> BandErrors(anchors[0].lowError, anchors[0].highError)
            after == -1 -> between(anchors[anchors.size - 2], anchors.last(), minutes)
            else -> between(anchors[maxOf(after - 1, 0)], anchors[after], minutes)
        }
    }

    private fun between(from: BandAnchor, to: BandAnchor, minutes: Double): BandErrors {
        val fraction = (minutes - from.minutes) / (to.minutes - from.minutes)
        return BandErrors(
            from.lowError + fraction * (to.lowError - from.lowError),
            from.highError + fraction * (to.highError - from.highError),
        )
    }

    companion object {
        private fun symmetric(minutes: Int, rmse: Double) =
            BandAnchor(minutes, 0.0 - rmse * INTERVAL_80_MULTIPLIER, rmse * INTERVAL_80_MULTIPLIER)

        /** The fallback until a personal table from the backtest exists (T09.12). */
        val population = BandTable(
            ModelVersion("band-population", 1),
            listOf(
                symmetric(0, 0.0),
                symmetric(30, RMSE_30_MG_DL),
                symmetric(60, RMSE_60_MG_DL),
                symmetric(120, RMSE_120_MG_DL),
            ),
        )
    }
}
