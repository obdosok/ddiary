package com.ddiary.forecast

private const val MS_PER_DAY = 24L * 60 * 60_000L

/** Chronological train/test split of backtest cases; the test set is never older than the train set. */
object ChronologicalSplit {
    data class Split(val train: List<BacktestCase>, val test: List<BacktestCase>)

    /** The test set holds the cases with `nowMs` in the [testDays] days ending at the newest case (half-open). */
    fun testLast(cases: List<BacktestCase>, testDays: Int): Split {
        require(testDays >= 1) { "testDays must be at least 1" }
        val sorted = cases.sortedBy { it.context.nowMs }
        val newest = sorted.lastOrNull()?.context?.nowMs
        val cutoff = (newest ?: 0L) - testDays * MS_PER_DAY
        val (train, test) = sorted.partition { newest != null && it.context.nowMs <= cutoff }
        return Split(train, test)
    }
}
