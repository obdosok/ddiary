package com.ddiary.model

/** One window from local 04:00 to the next, named by the local date it starts on (spec 0011 Behavior 15). */
data class BalanceWindow(val epochDay: Long, val startMs: Long, val endMs: Long)
