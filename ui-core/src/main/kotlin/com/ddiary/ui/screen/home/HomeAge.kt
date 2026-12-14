package com.ddiary.ui.screen.home

/** Reading age split for localized age copy (docs/specs/ui/0013-home-and-app-shell.md section 2). */
sealed interface HomeAge {
    data class Minutes(val minutes: Int) : HomeAge

    data class Hours(val hours: Int) : HomeAge

    data class HoursMinutes(val hours: Int, val minutes: Int) : HomeAge
}
