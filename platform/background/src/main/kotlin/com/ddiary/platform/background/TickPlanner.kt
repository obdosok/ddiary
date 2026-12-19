package com.ddiary.platform.background

internal object TickPlanner {
    const val MIN_INTERVAL_MS = 60_000L

    /** The next tick comes after the shortest interval a job accepts; no jobs means no tick. */
    fun plan(nowMs: Long, intervalsMs: List<Long>, canScheduleExact: Boolean): TickPlan? {
        val shortest = intervalsMs.minOrNull() ?: return null
        return TickPlan(nowMs + shortest.coerceAtLeast(MIN_INTERVAL_MS), canScheduleExact)
    }
}
