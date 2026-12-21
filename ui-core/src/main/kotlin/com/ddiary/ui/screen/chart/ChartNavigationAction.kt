package com.ddiary.ui.screen.chart

import java.time.LocalDate

/** User navigation actions of the chart screen (UI spec 0006). */
sealed interface ChartNavigationAction {
    data class DatePickerVisibilityChanged(val visible: Boolean) : ChartNavigationAction

    data class DateSelected(val date: LocalDate) : ChartNavigationAction

    data class FocusTime(val utcMs: Long, val utcOffsetSeconds: Int) : ChartNavigationAction

    data class FullscreenChanged(val visible: Boolean) : ChartNavigationAction

    /** The forecast slot's future headroom (0 without a forecast) extends the live window past now. */
    data class ForecastHeadroomChanged(val headroomMs: Long) : ChartNavigationAction
}
