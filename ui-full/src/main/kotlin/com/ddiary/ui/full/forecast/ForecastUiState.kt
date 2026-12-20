package com.ddiary.ui.full.forecast

/** What the forecast overlay shows (UI spec 0016 section 3); `:app-full` maps the engine result into it. */
sealed interface ForecastUiState {
    /** Loading, or no result yet: the overlay is absent and the chart stays untouched. */
    data object Hidden : ForecastUiState

    /**
     * A forecast line with its band. [defaultInsulinCurveHours] is non-null only while the insulin curve is the
     * default one, which is what shows the caveat line (module spec 0012 rule 8).
     */
    data class Success(
        val points: List<ForecastUiPoint>,
        val modelId: String,
        val modelVersion: Int,
        val lowConfidenceFromMinutes: Int?,
        val defaultInsulinCurveHours: Int?,
    ) : ForecastUiState

    data object InsufficientData : ForecastUiState

    /** The newest reading is older than 20 minutes; [minutes] is its age when known. */
    data class Stale(val minutes: Int?) : ForecastUiState

    data object Unavailable : ForecastUiState
}

/** True when the Forecast chip can be switched: there is a forecast, or one is still loading. */
val ForecastUiState.canToggle: Boolean
    get() = this is ForecastUiState.Success || this == ForecastUiState.Hidden
