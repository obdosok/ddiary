package com.ddiary.forecast

/** [skipped] counts cases whose result was not `OK`; a horizon without any sample is absent from its group. */
data class BacktestReport(
    val evaluated: Int,
    val skipped: Int,
    val byGroup: Map<BacktestGroup, List<HorizonStats>>,
) {
    fun stats(group: BacktestGroup, horizonMinutes: Int): HorizonStats? =
        byGroup[group]?.firstOrNull { it.horizonMinutes == horizonMinutes }
}
