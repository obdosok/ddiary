package com.ddiary.app.full

import com.ddiary.forecast.ForecastResult

/** What the provider knows about the live forecast: not run yet, a result, or a run that failed (UI spec 0016). */
internal sealed interface ForecastState {
    data object Loading : ForecastState

    data class Ready(val result: ForecastResult) : ForecastState

    data object Failed : ForecastState
}
