package com.ddiary.forecast

/** Error (predicted minus actual, mg/dL) statistics of [n] samples; [p10] and [p90] are linearly interpolated. */
data class ErrorStats(
    val n: Int,
    val bias: Double,
    val mae: Double,
    val rmse: Double,
    val p10: Double,
    val p90: Double,
) {
    companion object {
        private const val LOW_PERCENTILE = 0.1
        private const val HIGH_PERCENTILE = 0.9

        fun of(errors: List<Double>): ErrorStats {
            require(errors.isNotEmpty()) { "errors must not be empty" }
            val sorted = errors.sorted()
            return ErrorStats(
                n = errors.size,
                bias = errors.average(),
                mae = errors.map { kotlin.math.abs(it) }.average(),
                rmse = kotlin.math.sqrt(errors.map { it * it }.average()),
                p10 = percentile(sorted, LOW_PERCENTILE),
                p90 = percentile(sorted, HIGH_PERCENTILE),
            )
        }

        internal fun percentile(sorted: List<Double>, fraction: Double): Double {
            val rank = fraction * (sorted.size - 1)
            val lower = rank.toInt()
            val upper = minOf(lower + 1, sorted.size - 1)
            return sorted[lower] + (rank - lower) * (sorted[upper] - sorted[lower])
        }
    }
}
