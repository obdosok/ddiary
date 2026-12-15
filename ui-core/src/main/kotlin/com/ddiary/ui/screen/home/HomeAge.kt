package com.ddiary.ui.screen.home

/** Reading age split for localized age copy (docs/specs/ui/0013-home-and-app-shell.md section 2). */
sealed interface HomeAge {
    data class Minutes(val minutes: Int) : HomeAge

    data class Hours(val hours: Int) : HomeAge

    data class HoursMinutes(val hours: Int, val minutes: Int) : HomeAge
}

internal fun ageBetweenUtcMs(earlierMs: Long, laterMs: Long): HomeAge {
    val elapsedMs = (laterMs - earlierMs).coerceAtLeast(0L)
    val totalMinutes = ((elapsedMs + HALF_MINUTE_MS) / MINUTE_MS).toInt()
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> HomeAge.Minutes(minutes)
        minutes == 0 -> HomeAge.Hours(hours)
        else -> HomeAge.HoursMinutes(hours, minutes)
    }
}

private const val MINUTES_PER_HOUR = 60
private const val MINUTE_MS = 60_000L
private const val HALF_MINUTE_MS = 30_000L
