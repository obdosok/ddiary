package com.ddiary.platform.background

import com.ddiary.common.Clock

internal class TickScheduler(
    private val jobs: () -> List<BackgroundJob>,
    private val alarm: AlarmScheduler,
    private val clock: Clock,
) {
    /** Arms the next one-shot tick, or cancels the alarm when no job is active. */
    fun arm() {
        val plan = TickPlanner.plan(
            nowMs = clock.nowUtcEpochMs(),
            intervalsMs = jobs().map { it.maxTickIntervalMs },
            canScheduleExact = alarm.canScheduleExact(),
        )
        if (plan == null) alarm.cancel() else alarm.schedule(plan)
    }

    fun cancel() = alarm.cancel()
}
