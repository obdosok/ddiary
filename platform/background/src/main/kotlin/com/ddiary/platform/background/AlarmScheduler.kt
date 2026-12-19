package com.ddiary.platform.background

internal interface AlarmScheduler {
    fun canScheduleExact(): Boolean

    fun schedule(plan: TickPlan)

    fun cancel()
}
